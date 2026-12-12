package by.shved.apigatewayadv.client;

import by.shved.apigatewayadv.config.property.InternalSecurityProperties;
import by.shved.apigatewayadv.dto.login.LoginRequest;
import by.shved.apigatewayadv.dto.token.RefreshTokenRequest;
import by.shved.apigatewayadv.dto.token.TokenResponse;
import by.shved.apigatewayadv.dto.user.UserCredentialsRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class AuthenticationServiceClient {
    private static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";
    private final WebClient authenticationWebClient;
    private final InternalSecurityProperties properties;

    public AuthenticationServiceClient(
            @Qualifier("authenticationWebClient") WebClient authenticationWebClient,
            InternalSecurityProperties properties) {
        this.authenticationWebClient = authenticationWebClient;
        this.properties = properties;
    }

    public Mono<Void> saveCredentials(UserCredentialsRequest request) {
        return authenticationWebClient.post()
                .uri("/api/v1/auth/credentials")
                .header(INTERNAL_SECRET_HEADER, properties.secret())
                .bodyValue(request)
                .retrieve()
                .bodyToMono(Void.class);
    }

    public Mono<TokenResponse> login(LoginRequest request) {
        return authenticationWebClient.post()
                .uri("/api/v1/auth/login")
                .header(INTERNAL_SECRET_HEADER, properties.secret())
                .bodyValue(request)
                .retrieve()
                .bodyToMono(TokenResponse.class);
    }

    public Mono<TokenResponse> refresh(RefreshTokenRequest request) {
        return authenticationWebClient.post()
                .uri("/api/v1/auth/refresh")
                .header(INTERNAL_SECRET_HEADER, properties.secret())
                .bodyValue(request)
                .retrieve()
                .bodyToMono(TokenResponse.class);
    }
}