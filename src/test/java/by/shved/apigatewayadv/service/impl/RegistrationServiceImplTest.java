package by.shved.apigatewayadv.service.impl;

import by.shved.apigatewayadv.client.AuthenticationServiceClient;
import by.shved.apigatewayadv.client.UserServiceClient;
import by.shved.apigatewayadv.dto.registration.RegistrationRequest;
import by.shved.apigatewayadv.dto.registration.RegistrationResponse;
import by.shved.apigatewayadv.dto.user.UserCredentialsRequest;
import by.shved.apigatewayadv.dto.user.UserRequest;
import by.shved.apigatewayadv.dto.user.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceImplTest {
    @Mock
    private UserServiceClient userServiceClient;
    @Mock
    private AuthenticationServiceClient authenticationServiceClient;
    @InjectMocks
    private RegistrationServiceImpl registrationService;

    private RegistrationRequest registrationRequest;
    private UserResponse userResponse;

    @BeforeEach
    void setUp() {
        registrationRequest = new RegistrationRequest(
                "Ivan",
                "Ivanov",
                LocalDate.of(2000, 1, 1),
                "ivan@example.com",
                "ivan123",
                "password123"
        );
        userResponse = new UserResponse(
                1L,
                "Ivan",
                "Ivanov",
                LocalDate.of(2000, 1, 1),
                "ivan@example.com",
                true
        );
    }

    @Test
    void register_shouldReturnRegistrationResponse_whenRegistrationIsSuccessful() {
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.just(userResponse));
        when(authenticationServiceClient.saveCredentials(any(UserCredentialsRequest.class))).thenReturn(Mono.empty());

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .assertNext(response -> {
                    assertEquals(userResponse.id(), response.id());
                    assertEquals(userResponse.name(), response.name());
                    assertEquals(userResponse.surname(), response.surname());
                    assertEquals(userResponse.birthDate(), response.birthDate());
                    assertEquals(userResponse.email(), response.email());
                    assertEquals(userResponse.active(), response.active());
                })
                .verifyComplete();
        verify(userServiceClient, times(1)).createUser(any(UserRequest.class));
        verify(authenticationServiceClient, times(1))
                .saveCredentials(any(UserCredentialsRequest.class));
        verify(userServiceClient, never()).deleteUser(anyLong());
    }

    @Test
    void register_shouldPropagateError_whenUserCreationFails() {
        RuntimeException expectedException = new RuntimeException("User Service is unavailable");
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.error(expectedException));

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .expectErrorMatches(error -> error == expectedException)
                .verify();
        verify(userServiceClient, times(1)).createUser(any(UserRequest.class));
        verify(authenticationServiceClient, never()).saveCredentials(any(UserCredentialsRequest.class));
        verify(userServiceClient, never()).deleteUser(anyLong());
    }

    @Test
    void register_shouldDeleteCreatedUser_whenCredentialsSavingFails() {
        RuntimeException expectedException = new RuntimeException("Credentials saving failed");
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.just(userResponse));
        when(authenticationServiceClient.saveCredentials(any(UserCredentialsRequest.class)))
                .thenReturn(Mono.error(expectedException));
        when(userServiceClient.deleteUser(userResponse.id())).thenReturn(Mono.empty());

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .expectErrorMatches(error -> error == expectedException)
                .verify();
        assertEquals(0, expectedException.getSuppressed().length);
        verify(userServiceClient, times(1)).deleteUser(userResponse.id());
    }

    @Test
    void register_shouldTreat404AsSuccessfulRollback_withoutRetries() {
        RuntimeException credentialsException = new RuntimeException("Credentials saving failed");
        WebClientResponseException notFoundException = createResponseException(HttpStatus.NOT_FOUND);
        AtomicInteger deleteAttempts = new AtomicInteger(0);
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.just(userResponse));
        when(authenticationServiceClient.saveCredentials(any(UserCredentialsRequest.class)))
                .thenReturn(Mono.error(credentialsException));
        when(userServiceClient.deleteUser(userResponse.id()))
                .thenReturn(Mono.defer(() -> {
                    deleteAttempts.incrementAndGet();
                    return Mono.error(notFoundException);
                }));

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .expectErrorMatches(error -> error == credentialsException)
                .verify();
        assertEquals(1, deleteAttempts.get());
        assertEquals(0, credentialsException.getSuppressed().length);
    }

    @Test
    void register_shouldNotRetryRollback_whenDeleteUserReturns4xxClientError() {
        RuntimeException credentialsException = new RuntimeException("Credentials saving failed");
        WebClientResponseException forbiddenException = createResponseException(HttpStatus.FORBIDDEN);
        AtomicInteger deleteAttempts = new AtomicInteger(0);
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.just(userResponse));
        when(authenticationServiceClient.saveCredentials(any(UserCredentialsRequest.class)))
                .thenReturn(Mono.error(credentialsException));
        when(userServiceClient.deleteUser(userResponse.id()))
                .thenReturn(Mono.defer(() -> {
                    deleteAttempts.incrementAndGet();
                    return Mono.error(forbiddenException);
                }));

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .expectErrorMatches(error -> error == credentialsException)
                .verify();

        assertEquals(1, deleteAttempts.get());
        assertEquals(1, credentialsException.getSuppressed().length);
        assertSame(forbiddenException, credentialsException.getSuppressed()[0]);
    }

    @Test
    void register_shouldRetryRollbackAndSucceed_whenDeleteUserFailsWith5xxTemporarily() {
        RuntimeException credentialsException = new RuntimeException("Credentials saving failed");
        AtomicInteger deleteAttempts = new AtomicInteger(0);
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.just(userResponse));
        when(authenticationServiceClient.saveCredentials(any(UserCredentialsRequest.class)))
                .thenReturn(Mono.error(credentialsException));
        when(userServiceClient.deleteUser(userResponse.id()))
                .thenReturn(Mono.defer(() -> {
                    if (deleteAttempts.incrementAndGet() < 3) {
                        return Mono.error(createResponseException(HttpStatus.INTERNAL_SERVER_ERROR));
                    }
                    return Mono.empty();
                }));

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .expectErrorMatches(error -> error == credentialsException)
                .verify();
        assertEquals(3, deleteAttempts.get());
        assertEquals(0, credentialsException.getSuppressed().length);
    }

    @Test
    void register_shouldAddRollbackErrorAsSuppressed_whenNetworkRollbackFailsAfterRetries() {
        RuntimeException credentialsException = new RuntimeException("Credentials saving failed");
        WebClientRequestException networkException = new WebClientRequestException(
                new IOException("Connection refused"),
                HttpMethod.DELETE,
                URI.create("http://localhost:8081/api/v1/users/1"),
                HttpHeaders.EMPTY
        );
        AtomicInteger deleteAttempts = new AtomicInteger(0);
        when(userServiceClient.createUser(any(UserRequest.class))).thenReturn(Mono.just(userResponse));
        when(authenticationServiceClient.saveCredentials(any(UserCredentialsRequest.class)))
                .thenReturn(Mono.error(credentialsException));
        when(userServiceClient.deleteUser(userResponse.id()))
                .thenReturn(Mono.defer(() -> {
                    deleteAttempts.incrementAndGet();
                    return Mono.error(networkException);
                }));

        Mono<RegistrationResponse> result = registrationService.register(registrationRequest);

        StepVerifier.create(result)
                .expectErrorMatches(error -> error == credentialsException)
                .verify();
        assertEquals(3, deleteAttempts.get());
        assertEquals(1, credentialsException.getSuppressed().length);
        Throwable suppressed = credentialsException.getSuppressed()[0];
        assertTrue(Exceptions.isRetryExhausted(suppressed));
        assertSame(networkException, suppressed.getCause());
    }

    private WebClientResponseException createResponseException(HttpStatus status) {
        return WebClientResponseException.create(
                status.value(),
                status.getReasonPhrase(),
                HttpHeaders.EMPTY,
                new byte[0],
                StandardCharsets.UTF_8
        );
    }
}