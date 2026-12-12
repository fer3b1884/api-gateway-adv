package by.shved.apigatewayadv.service.impl;

import by.shved.apigatewayadv.client.AuthenticationServiceClient;
import by.shved.apigatewayadv.client.UserServiceClient;
import by.shved.apigatewayadv.dto.registration.RegistrationRequest;
import by.shved.apigatewayadv.dto.registration.RegistrationResponse;
import by.shved.apigatewayadv.dto.user.UserCredentialsRequest;
import by.shved.apigatewayadv.dto.user.UserRequest;
import by.shved.apigatewayadv.service.RegistrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationServiceImpl implements RegistrationService {
    private final UserServiceClient userServiceClient;
    private final AuthenticationServiceClient authenticationServiceClient;

    @Override
    public Mono<RegistrationResponse> register(RegistrationRequest request) {
        UserRequest userRequest = new UserRequest(
                request.name(),
                request.surname(),
                request.birthDate(),
                request.email()
        );
        return userServiceClient.createUser(userRequest)
                .flatMap(user -> {
                    UserCredentialsRequest credentialsRequest = new UserCredentialsRequest(
                            user.id(),
                            request.login(),
                            request.password()
                    );
                    return authenticationServiceClient.saveCredentials(credentialsRequest)
                            .thenReturn(new RegistrationResponse(
                                    user.id(),
                                    user.name(),
                                    user.surname(),
                                    user.birthDate(),
                                    user.email(),
                                    user.active()
                            ))
                            .onErrorResume(error -> rollbackRegistration(user.id(), error));
                });
    }

    private Mono<RegistrationResponse> rollbackRegistration(Long userId, Throwable originalError) {
        return userServiceClient.deleteUser(userId)
                .onErrorResume(WebClientResponseException.NotFound.class, ex -> Mono.empty())
                .retryWhen(Retry.backoff(2, Duration.ofMillis(200))
                        .filter(this::isRetryable)
                        .doBeforeRetry(signal -> log.warn(
                                "Retrying rollback deleteUser for userId={}, attempt={}",
                                userId,
                                signal.totalRetries() + 1
                        )))
                .onErrorResume(rollbackError -> {
                    log.error("Failed to rollback registration for userId={}", userId, rollbackError);
                    originalError.addSuppressed(rollbackError);
                    return Mono.empty();
                })
                .then(Mono.error(originalError));
    }

    private boolean isRetryable(Throwable throwable) {
        if (throwable instanceof WebClientResponseException responseException) {
            return responseException.getStatusCode().is5xxServerError();
        }
        return throwable instanceof WebClientRequestException;
    }
}
