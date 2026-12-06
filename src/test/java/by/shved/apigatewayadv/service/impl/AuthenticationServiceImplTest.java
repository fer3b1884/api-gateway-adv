package by.shved.apigatewayadv.service.impl;

import by.shved.apigatewayadv.client.AuthenticationServiceClient;
import by.shved.apigatewayadv.client.UserServiceClient;
import by.shved.apigatewayadv.dto.login.LoginRequest;
import by.shved.apigatewayadv.dto.token.RefreshTokenRequest;
import by.shved.apigatewayadv.dto.token.TokenResponse;
import by.shved.apigatewayadv.exception.UserDeactivatedException;
import by.shved.apigatewayadv.service.jwt.JwtPayload;
import by.shved.apigatewayadv.service.jwt.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.Optional;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {
    @Mock
    private AuthenticationServiceClient authenticationServiceClient;
    @Mock
    private UserServiceClient userServiceClient;
    @Mock
    private JwtService jwtService;
    @InjectMocks
    private AuthenticationServiceImpl authenticationService;

    @Test
    void login_whenUserIsActive_returnsTokens() {
        LoginRequest request = new LoginRequest("ivan123", "password123");
        TokenResponse expectedTokens = new TokenResponse(
                "access-token",
                "refresh-token",
                "Bearer",
                900L
        );
        when(authenticationServiceClient.login(request)).thenReturn(Mono.just(expectedTokens));
        when(jwtService.parseAndValidate("access-token", "ACCESS"))
                .thenReturn(Optional.of(new JwtPayload(10L, "ROLE_USER", "ACCESS")));
        when(userServiceClient.isUserActive(10L)).thenReturn(Mono.just(true));

        StepVerifier.create(authenticationService.login(request))
                .expectNext(expectedTokens)
                .verifyComplete();

        verify(userServiceClient).isUserActive(10L);
    }

    @Test
    void login_whenUserIsDeactivated_throwsUserDeactivatedException() {
        LoginRequest request = new LoginRequest("ivan123", "password123");
        TokenResponse tokens = new TokenResponse(
                "access-token",
                "refresh-token",
                "Bearer",
                900L
        );
        when(authenticationServiceClient.login(request)).thenReturn(Mono.just(tokens));
        when(jwtService.parseAndValidate("access-token", "ACCESS"))
                .thenReturn(Optional.of(new JwtPayload(10L, "ROLE_USER", "ACCESS")));
        when(userServiceClient.isUserActive(10L)).thenReturn(Mono.just(false));

        StepVerifier.create(authenticationService.login(request))
                .expectError(UserDeactivatedException.class)
                .verify();
    }

    @Test
    void login_whenReturnedAccessTokenIsInvalid_throwsIllegalStateException() {
        LoginRequest request = new LoginRequest("ivan123", "password123");
        TokenResponse tokens = new TokenResponse(
                "broken-access-token",
                "refresh-token",
                "Bearer",
                900L
        );
        when(authenticationServiceClient.login(request)).thenReturn(Mono.just(tokens));
        when(jwtService.parseAndValidate("broken-access-token", "ACCESS"))
                .thenReturn(Optional.empty());

        StepVerifier.create(authenticationService.login(request))
                .expectError(IllegalStateException.class)
                .verify();

        verify(userServiceClient, never()).isUserActive(anyLong());
    }

    @Test
    void refresh_whenTokenIsValidAndUserIsActive_returnsNewTokens() {
        RefreshTokenRequest request = new RefreshTokenRequest("valid-refresh-token");
        TokenResponse newTokens = new TokenResponse(
                "new-access",
                "new-refresh",
                "Bearer",
                900L
        );
        when(jwtService.parseAndValidate("valid-refresh-token", "REFRESH"))
                .thenReturn(Optional.of(new JwtPayload(10L, "ROLE_USER", "REFRESH")));
        when(userServiceClient.isUserActive(10L)).thenReturn(Mono.just(true));
        when(authenticationServiceClient.refresh(request)).thenReturn(Mono.just(newTokens));

        StepVerifier.create(authenticationService.refresh(request))
                .expectNext(newTokens)
                .verifyComplete();

        verify(userServiceClient).isUserActive(10L);
        verify(authenticationServiceClient).refresh(request);
    }

    @Test
    void refresh_whenUserIsDeactivated_throwsUserDeactivatedExceptionWithoutCallingAuthService() {
        RefreshTokenRequest request = new RefreshTokenRequest("valid-refresh-token");
        when(jwtService.parseAndValidate("valid-refresh-token", "REFRESH"))
                .thenReturn(Optional.of(new JwtPayload(10L, "ROLE_USER", "REFRESH")));
        when(userServiceClient.isUserActive(10L)).thenReturn(Mono.just(false));

        StepVerifier.create(authenticationService.refresh(request))
                .expectError(UserDeactivatedException.class)
                .verify();

        verify(authenticationServiceClient, never()).refresh(request);
    }

    @Test
    void refresh_whenTokenCannotBeParsedLocally_delegatesDirectlyToAuthService() {
        RefreshTokenRequest request = new RefreshTokenRequest("expired-or-invalid-token");
        TokenResponse fallbackResponse = new TokenResponse(
                "a",
                "r",
                "Bearer",
                900L
        );
        when(jwtService.parseAndValidate("expired-or-invalid-token", "REFRESH"))
                .thenReturn(Optional.empty());
        when(authenticationServiceClient.refresh(request)).thenReturn(Mono.just(fallbackResponse));

        StepVerifier.create(authenticationService.refresh(request))
                .expectNext(fallbackResponse)
                .verifyComplete();

        verify(userServiceClient, never()).isUserActive(anyLong());
        verify(authenticationServiceClient).refresh(request);
    }
}