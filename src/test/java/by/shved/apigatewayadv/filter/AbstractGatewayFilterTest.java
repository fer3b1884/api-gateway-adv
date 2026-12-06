package by.shved.apigatewayadv.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
abstract class AbstractGatewayFilterTest {
    @Mock
    protected GatewayFilterChain filterChain;

    protected ObjectMapper objectMapper;
    protected MockServerWebExchange exchange;

    @BeforeEach
    void setUpBase() {
        objectMapper = new ObjectMapper();
        lenient().when(filterChain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());
    }

    protected void createGetExchange(String path) {
        exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
    }

    protected void createGetExchange(String path, String headerName, String headerValue) {
        exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get(path)
                        .header(headerName, headerValue)
                        .build()
        );
    }

    protected void createPostExchange(String path, String headerName, String headerValue) {
        exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post(path)
                        .header(headerName, headerValue)
                        .build()
        );
    }

    protected void executeFilter(GlobalFilter filter) {
        StepVerifier.create(filter.filter(exchange, filterChain))
                .verifyComplete();
    }

    protected ServerWebExchange assertFilterChainContinuedAndCaptureExchange() {
        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(filterChain).filter(captor.capture());
        return captor.getValue();
    }

    protected void assertFilterChainStoppedWithUnauthorizedJson() throws Exception {
        verify(filterChain, never()).filter(any());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON, exchange.getResponse().getHeaders().getContentType());

        String body = exchange.getResponse().getBodyAsString().block();
        assertNotNull(body);
        JsonNode json = objectMapper.readTree(body);
        assertEquals(401, json.get("status").asInt());
        assertNotNull(json.get("detail"));
    }
}