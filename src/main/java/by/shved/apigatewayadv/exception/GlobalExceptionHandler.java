package by.shved.apigatewayadv.exception;

import io.netty.channel.ConnectTimeoutException;
import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.handler.timeout.WriteTimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(WebClientResponseException.class)
    public ProblemDetail handleDownstreamResponse(WebClientResponseException exception, ServerHttpRequest request) {
        HttpStatusCode downstreamStatus = exception.getStatusCode();
        if (downstreamStatus.is4xxClientError()) {
            String detail = extractDownstreamDetail(exception);
            log.warn(
                    "Downstream client error: {} {} -> {} ({})",
                    request.getMethod(),
                    request.getURI().getPath(),
                    downstreamStatus.value(),
                    detail
            );
            HttpStatus resolved = HttpStatus.resolve(downstreamStatus.value());
            String title = resolved != null ? resolved.getReasonPhrase() : "Client Error";
            return createProblemDetail(
                    downstreamStatus,
                    detail,
                    title,
                    request
            );
        }
        log.error(
                "Downstream server error: {} {} -> {}",
                request.getMethod(),
                request.getURI().getPath(),
                downstreamStatus.value(),
                exception
        );
        return createProblemDetail(
                HttpStatus.BAD_GATEWAY,
                "Downstream service returned an internal error",
                "Bad Gateway",
                request
        );
    }

    @ExceptionHandler(WebClientRequestException.class)
    public ProblemDetail handleDownstreamRequestError(WebClientRequestException exception, ServerHttpRequest request) {
        if (isTimeout(exception)) {
            log.error(
                    "Downstream request timed out: {} {}",
                    request.getMethod(),
                    request.getURI().getPath(),
                    exception
            );
            return createProblemDetail(
                    HttpStatus.GATEWAY_TIMEOUT,
                    "Downstream service did not respond in time",
                    "Gateway Timeout",
                    request
            );
        }
        log.error(
                "Downstream service unavailable: {} {}",
                request.getMethod(),
                request.getURI().getPath(),
                exception
        );
        return createProblemDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Downstream service is temporarily unavailable",
                "Service Unavailable",
                request
        );
    }

    @ExceptionHandler(TimeoutException.class)
    public ProblemDetail handleReactorTimeout(TimeoutException exception, ServerHttpRequest request) {
        log.error(
                "Gateway request timed out: {} {}",
                request.getMethod(),
                request.getURI().getPath(),
                exception
        );
        return createProblemDetail(
                HttpStatus.GATEWAY_TIMEOUT,
                "Request to downstream service timed out",
                "Gateway Timeout",
                request
        );
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public ProblemDetail handleValidation(WebExchangeBindException exception, ServerHttpRequest request) {
        String detail = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Validation failed: {} {}", request.getMethod(), request.getURI().getPath());
        return createProblemDetail(
                HttpStatus.BAD_REQUEST,
                detail,
                "Validation Error",
                request
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleResponseStatus(ResponseStatusException exception, ServerHttpRequest request) {
        HttpStatusCode status = exception.getStatusCode();
        HttpStatus resolved = HttpStatus.resolve(status.value());
        String title = resolved != null ? resolved.getReasonPhrase() : "Request Error";
        String detail = exception.getReason() != null ? exception.getReason() : title;

        log.warn(
                "Gateway request error: {} {} -> {} ({})",
                request.getMethod(),
                request.getURI().getPath(),
                status.value(),
                detail
        );
        return createProblemDetail(status, detail, title, request);
    }

    @ExceptionHandler(UserDeactivatedException.class)
    public ProblemDetail handleUserDeactivated(UserDeactivatedException exception, ServerHttpRequest request) {
        log.warn("Deactivated user access attempt: {} {}", request.getMethod(), request.getURI().getPath());
        return createProblemDetail(
                HttpStatus.FORBIDDEN,
                exception.getMessage(),
                "Forbidden",
                request
        );
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception, ServerHttpRequest request) {
        log.error(
                "Unexpected gateway error: {} {}",
                request.getMethod(),
                request.getURI().getPath(),
                exception
        );
        return createProblemDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred",
                "Internal Server Error",
                request
        );
    }

    private String extractDownstreamDetail(WebClientResponseException exception) {
        try {
            ProblemDetail downstreamProblem = exception.getResponseBodyAs(ProblemDetail.class);
            if (downstreamProblem != null
                    && downstreamProblem.getDetail() != null
                    && !downstreamProblem.getDetail().isBlank()) {
                return downstreamProblem.getDetail();
            }
        } catch (Exception ignored) {
            log.debug("Failed to parse downstream error body as ProblemDetail", ignored);
            // if the downstream response is not a valid ProblemDetail.
        }
        return "Downstream service returned an error";
    }

    private boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof TimeoutException
                    || current instanceof ReadTimeoutException
                    || current instanceof WriteTimeoutException
                    || current instanceof ConnectTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private ProblemDetail createProblemDetail(
            HttpStatusCode status,
            String detail,
            String title,
            ServerHttpRequest request) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setTitle(title);
        problemDetail.setInstance(URI.create(request.getURI().getPath()));
        return problemDetail;
    }
}
