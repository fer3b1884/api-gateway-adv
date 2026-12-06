package by.shved.apigatewayadv.filter;

import by.shved.apigatewayadv.config.property.JwtProperties;
import by.shved.apigatewayadv.service.jwt.JwtService;
import by.shved.apigatewayadv.util.JwtTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthenticationFilterTest extends AbstractGatewayFilterTest {
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        JwtService jwtService = new JwtService(new JwtProperties(JwtTestUtils.TEST_SECRET));
        filter = new JwtAuthenticationFilter(objectMapper, jwtService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh"
    })
    void filter_whenPublicPath_continuesChainWithoutTokenAndStripsInternalSecret(String publicPath) {
        createPostExchange(publicPath, "X-Internal-Secret", "forged-secret");

        executeFilter(filter);

        ServerWebExchange forwarded = assertFilterChainContinuedAndCaptureExchange();
        assertNull(forwarded.getRequest().getHeaders().getFirst("X-Internal-Secret"));
    }

    @ParameterizedTest
    @CsvSource({
            "1, ROLE_USER",
            "2, ROLE_ADMIN"
    })
    void filter_whenAccessTokenIsValid_continuesChainAndStripsInternalSecret(Long userId, String role) {
        String token = JwtTestUtils.createAccessToken(JwtTestUtils.TEST_SECRET, userId, role);
        exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users/" + userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-Internal-Secret", "forged-secret")
                        .build()
        );

        executeFilter(filter);

        ServerWebExchange forwarded = assertFilterChainContinuedAndCaptureExchange();
        assertEquals("Bearer " + token, forwarded.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        assertNull(forwarded.getRequest().getHeaders().getFirst("X-Internal-Secret"));
    }

    @Test
    void filter_whenAuthorizationHeaderIsMissing_rejectsWithUnauthorizedJson() throws Exception {
        createGetExchange("/api/v1/users/1");

        executeFilter(filter);

        assertFilterChainStoppedWithUnauthorizedJson();
    }

    static Stream<String> invalidAuthorizationHeaders() {
        Instant now = Instant.now();
        return Stream.of(
                "Basic some-token",
                "Bearer ",
                "Bearer    ",
                "Bearer invalid-token",
                "Bearer " + JwtTestUtils.createToken(
                        JwtTestUtils.TEST_SECRET,
                        "1",
                        Map.of(
                                "role", "ROLE_USER",
                                "tokenType", "ACCESS"
                        ),
                        now.minusSeconds(3600),
                        now.minusSeconds(60)
                ),
                "Bearer " + JwtTestUtils.createAccessToken(JwtTestUtils.ANOTHER_SECRET, 1L, "ROLE_USER"),
                "Bearer " + JwtTestUtils.createToken(
                        JwtTestUtils.TEST_SECRET,
                        "1",
                        Map.of(
                                "role", "ROLE_USER",
                                "tokenType", "REFRESH"
                        ),
                        now,
                        now.plusSeconds(3600)
                ),
                "Bearer " + JwtTestUtils.createToken(
                        JwtTestUtils.TEST_SECRET,
                        "1",
                        Map.of(
                                "role", "ROLE_SUPERUSER",
                                "tokenType", "ACCESS"
                        ),
                        now,
                        now.plusSeconds(3600)
                ),
                "Bearer " + JwtTestUtils.createToken(
                        JwtTestUtils.TEST_SECRET,
                        "1",
                        Map.of("tokenType", "ACCESS"),
                        now,
                        now.plusSeconds(3600)
                ),
                "Bearer " + JwtTestUtils.createToken(
                        JwtTestUtils.TEST_SECRET,
                        "invalid-user-id",
                        Map.of(
                                "role", "ROLE_USER",
                                "tokenType", "ACCESS"
                        ),
                        now,
                        now.plusSeconds(3600)
                ),
                "Bearer " + JwtTestUtils.createAccessToken(JwtTestUtils.TEST_SECRET, -1L, "ROLE_USER"),
                "Bearer " + JwtTestUtils.createAccessToken(JwtTestUtils.TEST_SECRET, 0L, "ROLE_USER")
        );
    }

    @ParameterizedTest
    @MethodSource("invalidAuthorizationHeaders")
    void filter_whenAuthorizationHeaderIsInvalid_rejectsWithUnauthorizedJson(String authorizationHeader)
            throws Exception {
        createGetExchange("/api/v1/users/1", HttpHeaders.AUTHORIZATION, authorizationHeader);

        executeFilter(filter);

        assertFilterChainStoppedWithUnauthorizedJson();
    }
}