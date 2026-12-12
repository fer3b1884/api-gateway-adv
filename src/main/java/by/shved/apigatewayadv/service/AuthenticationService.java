package by.shved.apigatewayadv.service;

import by.shved.apigatewayadv.dto.login.LoginRequest;
import by.shved.apigatewayadv.dto.token.RefreshTokenRequest;
import by.shved.apigatewayadv.dto.token.TokenResponse;
import reactor.core.publisher.Mono;

public interface AuthenticationService {
    Mono<TokenResponse> login(LoginRequest request);
    Mono<TokenResponse> refresh(RefreshTokenRequest request);
}