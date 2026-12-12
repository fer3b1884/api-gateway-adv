package by.shved.apigatewayadv.service.jwt;

import by.shved.apigatewayadv.config.property.JwtProperties;
import by.shved.apigatewayadv.util.JwtTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(new JwtProperties(JwtTestUtils.TEST_SECRET));
    }

    @Test
    void parseAndValidate_whenAccessTokenIsValid_returnsPayload() {
        String token = JwtTestUtils.createAccessToken(JwtTestUtils.TEST_SECRET, 15L, "ROLE_USER");

        Optional<JwtPayload> result = jwtService.parseAndValidate(token, "ACCESS");

        assertTrue(result.isPresent());
        assertEquals(15L, result.get().userId());
        assertEquals("ROLE_USER", result.get().role());
        assertEquals("ACCESS", result.get().tokenType());
    }

    @Test
    void parseAndValidate_whenRefreshTokenIsValid_returnsPayload() {
        String token = JwtTestUtils.createRefreshToken(JwtTestUtils.TEST_SECRET, 1L, "ROLE_ADMIN");

        Optional<JwtPayload> result = jwtService.parseAndValidate(token, "REFRESH");

        assertTrue(result.isPresent());
        assertEquals(1L, result.get().userId());
        assertEquals("ROLE_ADMIN", result.get().role());
        assertEquals("REFRESH", result.get().tokenType());
    }

    @Test
    void parseAndValidate_whenTokenTypeDoesNotMatchExpected_returnsEmpty() {
        String refreshToken = JwtTestUtils.createRefreshToken(JwtTestUtils.TEST_SECRET, 15L, "ROLE_USER");

        Optional<JwtPayload> result = jwtService.parseAndValidate(refreshToken, "ACCESS");

        assertTrue(result.isEmpty());
    }

    @Test
    void parseAndValidate_whenTokenIsExpired_returnsEmpty() {
        Instant now = Instant.now();
        String expiredToken = JwtTestUtils.createToken(
                JwtTestUtils.TEST_SECRET,
                "15",
                Map.of("role", "ROLE_USER", "tokenType", "ACCESS"),
                now.minusSeconds(3600),
                now.minusSeconds(60)
        );

        Optional<JwtPayload> result = jwtService.parseAndValidate(expiredToken, "ACCESS");

        assertTrue(result.isEmpty());
    }

    @Test
    void parseAndValidate_whenTokenIsSignedWithDifferentKey_returnsEmpty() {
        String foreignToken = JwtTestUtils.createAccessToken(JwtTestUtils.ANOTHER_SECRET, 15L, "ROLE_USER");

        Optional<JwtPayload> result = jwtService.parseAndValidate(foreignToken, "ACCESS");

        assertTrue(result.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "not-a-number"})
    void parseAndValidate_whenSubjectIsInvalid_returnsEmpty(String invalidSubject) {
        Instant now = Instant.now();
        String token = JwtTestUtils.createToken(
                JwtTestUtils.TEST_SECRET,
                invalidSubject,
                Map.of("role", "ROLE_USER", "tokenType", "ACCESS"),
                now,
                now.plusSeconds(300)
        );

        Optional<JwtPayload> result = jwtService.parseAndValidate(token, "ACCESS");

        assertTrue(result.isEmpty());
    }

    @Test
    void parseAndValidate_whenRoleIsUnknown_returnsEmpty() {
        String token = JwtTestUtils.createAccessToken(JwtTestUtils.TEST_SECRET, 15L, "ROLE_GUEST");

        Optional<JwtPayload> result = jwtService.parseAndValidate(token, "ACCESS");

        assertTrue(result.isEmpty());
    }

    @Test
    void parseAndValidate_whenRequiredClaimsAreMissing_returnsEmpty() {
        Instant now = Instant.now();
        String tokenWithoutClaims = JwtTestUtils.createToken(
                JwtTestUtils.TEST_SECRET,
                "15",
                Map.of(),
                now,
                now.plusSeconds(300)
        );

        Optional<JwtPayload> result = jwtService.parseAndValidate(tokenWithoutClaims, "ACCESS");

        assertTrue(result.isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "malformed.token.value"})
    void parseAndValidate_whenTokenStringIsBlankOrMalformed_returnsEmpty(String badToken) {
        assertTrue(jwtService.parseAndValidate(badToken, "ACCESS").isEmpty());
    }

    @Test
    void parseAndValidate_whenExpectedTokenTypeIsNull_returnsEmpty() {
        String token = JwtTestUtils.createAccessToken(JwtTestUtils.TEST_SECRET, 15L, "ROLE_USER");

        assertTrue(jwtService.parseAndValidate(token, null).isEmpty());
    }
}