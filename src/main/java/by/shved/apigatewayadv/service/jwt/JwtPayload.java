package by.shved.apigatewayadv.service.jwt;

public record JwtPayload(
        Long userId,
        String role,
        String tokenType
) {
}
