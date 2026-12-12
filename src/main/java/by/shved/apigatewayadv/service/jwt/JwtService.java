package by.shved.apigatewayadv.service.jwt;

import by.shved.apigatewayadv.config.property.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Optional;
import java.util.Set;

@Component
public class JwtService {
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TOKEN_TYPE = "tokenType";
    public static final String TOKEN_TYPE_ACCESS = "ACCESS";
    public static final String TOKEN_TYPE_REFRESH = "REFRESH";
    private static final Set<String> ALLOWED_ROLES = Set.of("ROLE_ADMIN", "ROLE_USER");

    private final JwtParser jwtParser;

    public JwtService(JwtProperties jwtProperties) {
        SecretKey signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtProperties.secret()));
        this.jwtParser = Jwts.parser()
                .verifyWith(signingKey)
                .build();
    }

    public Optional<JwtPayload> parseAndValidate(String token, String expectedTokenType) {
        if (token == null || token.isBlank() || expectedTokenType == null) {
            return Optional.empty();
        }
        try {
            Claims claims = jwtParser
                    .parseSignedClaims(token)
                    .getPayload();
            String subject = claims.getSubject();
            String role = claims.get(CLAIM_ROLE, String.class);
            String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);

            if (subject == null || role == null || tokenType == null) {
                return Optional.empty();
            }
            long userId = Long.parseLong(subject);
            if (userId <= 0 || !expectedTokenType.equals(tokenType) || !ALLOWED_ROLES.contains(role)) {
                return Optional.empty();
            }
            return Optional.of(new JwtPayload(userId, role, tokenType));
        } catch (JwtException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
