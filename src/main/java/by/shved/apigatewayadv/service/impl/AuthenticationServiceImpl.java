package by.shved.apigatewayadv.service.impl;

import by.shved.apigatewayadv.client.AuthenticationServiceClient;
import by.shved.apigatewayadv.client.UserServiceClient;
import by.shved.apigatewayadv.dto.login.LoginRequest;
import by.shved.apigatewayadv.dto.token.RefreshTokenRequest;
import by.shved.apigatewayadv.dto.token.TokenResponse;
import by.shved.apigatewayadv.exception.UserDeactivatedException;
import by.shved.apigatewayadv.service.AuthenticationService;
import by.shved.apigatewayadv.service.jwt.JwtPayload;
import by.shved.apigatewayadv.service.jwt.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthenticationServiceImpl implements AuthenticationService {
    private static final String ACCESS_TOKEN_TYPE = "ACCESS";
    private static final String REFRESH_TOKEN_TYPE = "REFRESH";

    private final AuthenticationServiceClient authenticationServiceClient;
    private final UserServiceClient userServiceClient;
    private final JwtService jwtService;

    @Override
    public Mono<TokenResponse> login(LoginRequest request) {
        return authenticationServiceClient.login(request)
                .flatMap(tokens -> {
                    Long userId = jwtService.parseAndValidate(tokens.accessToken(), ACCESS_TOKEN_TYPE)
                            .map(JwtPayload::userId)
                            .orElseThrow(() -> new IllegalStateException("Invalid access token returned by auth service"));
                    return ensureUserIsActive(userId).thenReturn(tokens);
                });
    }

    @Override
    public Mono<TokenResponse> refresh(RefreshTokenRequest request) {
        Optional<JwtPayload> refreshPayload = jwtService.parseAndValidate(request.refreshToken(), REFRESH_TOKEN_TYPE);
        if (refreshPayload.isEmpty()) {
            return authenticationServiceClient.refresh(request);
        }
        Long userId = refreshPayload.get().userId();
        return ensureUserIsActive(userId)
                .then(Mono.defer(() -> authenticationServiceClient.refresh(request)));
    }

    private Mono<Void> ensureUserIsActive(Long userId) {
        return userServiceClient.isUserActive(userId)
                .flatMap(isActive -> isActive
                        ? Mono.empty()
                        : Mono.error(new UserDeactivatedException("User account is deactivated")));
    }
}
