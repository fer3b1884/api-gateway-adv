package by.shved.apigatewayadv.integration;

import by.shved.apigatewayadv.config.property.InternalSecurityProperties;
import by.shved.apigatewayadv.config.property.JwtProperties;
import by.shved.apigatewayadv.dto.registration.RegistrationRequest;
import by.shved.apigatewayadv.util.JwtTestUtils;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class GatewayIntegrationTest {
    private static final MockWebServer userServiceMock = new MockWebServer();
    private static final MockWebServer authenticationServiceMock = new MockWebServer();

    @Autowired
    private WebTestClient webTestClient;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtProperties jwtProperties;
    @Autowired
    private InternalSecurityProperties internalSecurityProperties;

    @BeforeAll
    static void startMockWebServers() throws IOException {
        userServiceMock.start(0);
        authenticationServiceMock.start(0);
    }

    @DynamicPropertySource
    static void registerDynamicProperties(DynamicPropertyRegistry registry) {
        registry.add("services.user.base-url", () -> userServiceMock.url("/").toString());
        registry.add("services.authentication.base-url", () -> authenticationServiceMock.url("/").toString());
    }

    @AfterAll
    static void shutdownMockWebServers() throws IOException {
        userServiceMock.shutdown();
        authenticationServiceMock.shutdown();
    }

    @Test
    void register_shouldCreateUserAndCredentials_whenRequestIsValid() throws Exception {
        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(201)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .setBody(createdUserJson())
        );
        authenticationServiceMock.enqueue(
                new MockResponse().setResponseCode(204)
        );

        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(validRegistrationRequest())
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isEqualTo(1)
                .jsonPath("$.name").isEqualTo("Ivan")
                .jsonPath("$.surname").isEqualTo("Ivanov")
                .jsonPath("$.email").isEqualTo("ivan@example.com")
                .jsonPath("$.active").isEqualTo(true);

        RecordedRequest userRequest = takeRequest(userServiceMock);
        JsonNode userRequestBody = objectMapper.readTree(userRequest.getBody().readUtf8());
        RecordedRequest credentialsRequest = takeRequest(authenticationServiceMock);
        JsonNode credentialsRequestBody = objectMapper.readTree(credentialsRequest.getBody().readUtf8());

        assertEquals("POST", userRequest.getMethod());
        assertEquals("/api/v1/users", userRequest.getPath());
        assertEquals("Ivan", userRequestBody.get("name").asString());
        assertEquals("Ivanov", userRequestBody.get("surname").asString());
        assertEquals("ivan@example.com", userRequestBody.get("email").asString());
        assertEquals(internalSecurityProperties.secret(), userRequest.getHeader("X-Internal-Secret"));

        assertEquals("POST", credentialsRequest.getMethod());
        assertEquals("/api/v1/auth/credentials", credentialsRequest.getPath());
        assertEquals(1L, credentialsRequestBody.get("userId").asLong());
        assertEquals("ivan123", credentialsRequestBody.get("login").asString());
        assertEquals("password123", credentialsRequestBody.get("password").asString());
        assertEquals(internalSecurityProperties.secret(), credentialsRequest.getHeader("X-Internal-Secret"));
    }

    @Test
    void register_shouldReturnConflict_whenUserEmailAlreadyExists() throws Exception {
        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(409)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                        .setBody("""
                                {
                                    "status": 409,
                                    "title": "Duplicate resource",
                                    "detail": "User with email ivan@example.com already exists"
                                }
                                """)
        );

        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(validRegistrationRequest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.status").isEqualTo(409)
                .jsonPath("$.detail").isEqualTo("User with email ivan@example.com already exists");

        takeRequest(userServiceMock);
        assertNull(authenticationServiceMock.takeRequest(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void register_shouldReturnConflictAndRollbackUser_whenLoginAlreadyExists() throws Exception {
        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(201)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .setBody(createdUserJson())
        );
        authenticationServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(409)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                        .setBody("""
                                {
                                    "status": 409,
                                    "title": "Duplicate resource",
                                    "detail": "Credentials with login ivan123 already exists"
                                }
                                """)
        );
        userServiceMock.enqueue(new MockResponse().setResponseCode(204));

        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(validRegistrationRequest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.status").isEqualTo(409)
                .jsonPath("$.detail").isEqualTo("Credentials with login ivan123 already exists");

        takeRequest(userServiceMock);
        takeRequest(authenticationServiceMock);
        RecordedRequest deleteRequest = takeRequest(userServiceMock);
        assertEquals("DELETE", deleteRequest.getMethod());
        assertEquals("/api/v1/users/1", deleteRequest.getPath());
    }

    @Test
    void register_shouldReturnBadGateway_whenUserCreationFailsWith500() throws Exception {
        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(500)
                        .setBody("User Service error")
        );

        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(validRegistrationRequest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.BAD_GATEWAY)
                .expectBody()
                .jsonPath("$.status").isEqualTo(502);

        RecordedRequest userRequest = takeRequest(userServiceMock);
        assertEquals("POST", userRequest.getMethod());
        assertEquals("/api/v1/users", userRequest.getPath());
        assertNull(authenticationServiceMock.takeRequest(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void register_shouldRollbackUserAndReturnBadGateway_whenCredentialsSavingFailsWith500() throws Exception {
        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(201)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .setBody(createdUserJson())
        );
        authenticationServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(500)
                        .setBody("Credentials saving failed")
        );
        userServiceMock.enqueue(
                new MockResponse().setResponseCode(204)
        );

        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(validRegistrationRequest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.BAD_GATEWAY)
                .expectBody()
                .jsonPath("$.status").isEqualTo(502);

        takeRequest(userServiceMock);
        takeRequest(authenticationServiceMock);
        RecordedRequest deleteRequest = takeRequest(userServiceMock);
        assertEquals("DELETE", deleteRequest.getMethod());
        assertEquals("/api/v1/users/1", deleteRequest.getPath());
        assertEquals(internalSecurityProperties.secret(), deleteRequest.getHeader("X-Internal-Secret"));
    }

    @Test
    void register_shouldReturnGatewayTimeout_whenUserServiceTimesOut() throws Exception {
        userServiceMock.enqueue(
                new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        );
        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(validRegistrationRequest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.GATEWAY_TIMEOUT)
                .expectBody()
                .jsonPath("$.status").isEqualTo(504);
        takeRequest(userServiceMock);
    }

    @Test
    void register_shouldReturnBadRequest_whenRequestIsInvalid() throws InterruptedException {
        RegistrationRequest invalidRequest = new RegistrationRequest(
                "",
                "Ivanov",
                LocalDate.of(2000, 1, 1),
                "invalid-email",
                "ivan123",
                "password123"
        );
        webTestClient.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(invalidRequest)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.status").isEqualTo(400);
        assertNull(userServiceMock.takeRequest(200, TimeUnit.MILLISECONDS));
        assertNull(authenticationServiceMock.takeRequest(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void gateway_shouldReturnNotFound_whenPathDoesNotExist() {
        webTestClient.get()
                .uri("/api/v1/cards")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.status").isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "Bearer invalid-jwt-token"
    })
    void filter_shouldReturnUnauthorizedWithJsonBody_whenAuthorizationIsMissingOrInvalid(String authHeader)
            throws InterruptedException {
        var requestSpec = webTestClient.get().uri("/api/v1/users/1");
        if (!authHeader.isEmpty()) {
            requestSpec.header(HttpHeaders.AUTHORIZATION, authHeader);
        }

        requestSpec.exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.detail").exists();

        assertNull(userServiceMock.takeRequest(200, TimeUnit.MILLISECONDS));
    }

    @Test
    void filter_shouldForwardRequestAndStripExternalInternalSecret_whenTokenIsValid() throws Exception {
        String accessToken = JwtTestUtils.createAccessToken(jwtProperties.secret(), 1L, "ROLE_USER");
        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(200)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .setBody(createdUserJson())
        );
        webTestClient.get()
                .uri("/api/v1/users/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header("X-Internal-Secret", "spoofed-client-secret")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(1);
        RecordedRequest forwardedRequest = takeRequest(userServiceMock);
        assertEquals("/api/v1/users/1", forwardedRequest.getPath());
        assertEquals("Bearer " + accessToken, forwardedRequest.getHeader(HttpHeaders.AUTHORIZATION));
        assertNull(forwardedRequest.getHeader("X-Internal-Secret"));
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/auth/login, true, 200",
            "/api/v1/auth/login, false, 403",
            "/api/v1/auth/refresh, true, 200",
            "/api/v1/auth/refresh, false, 403"
    })
    void authEndpoints_shouldCheckUserActiveStatus(String endpoint, boolean isActive, int expectedStatus)
            throws Exception {
        String accessToken = JwtTestUtils.createAccessToken(jwtProperties.secret(), 1L, "ROLE_USER");
        String refreshToken = JwtTestUtils.createRefreshToken(jwtProperties.secret(), 1L, "ROLE_USER");
        String tokensBody = """
                {
                    "accessToken": "%s",
                    "refreshToken": "%s",
                    "tokenType": "Bearer",
                    "expiresIn": 300
                }
                """.formatted(accessToken, refreshToken);

        userServiceMock.enqueue(
                new MockResponse()
                        .setResponseCode(200)
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .setBody(String.valueOf(isActive))
        );
        if (endpoint.endsWith("/login") || isActive) {
            authenticationServiceMock.enqueue(
                    new MockResponse()
                            .setResponseCode(200)
                            .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .setBody(tokensBody)
            );
        }

        String requestBody = endpoint.endsWith("/login")
                ? """
                  {
                    "login": "ivan123", 
                    "password": "password123"
                  }
                  """
                : """
                  {
                    "refreshToken": "%s"
                  }
                  """.formatted(refreshToken);

        webTestClient.post()
                .uri(endpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .exchange()
                .expectStatus().isEqualTo(expectedStatus);

        takeRequest(userServiceMock);
        if (endpoint.endsWith("/login") || isActive) {
            takeRequest(authenticationServiceMock);
        } else {
            assertNull(authenticationServiceMock.takeRequest(200, TimeUnit.MILLISECONDS));
        }
    }

    private RegistrationRequest validRegistrationRequest() {
        return new RegistrationRequest(
                "Ivan",
                "Ivanov",
                LocalDate.of(2000, 1, 1),
                "ivan@example.com",
                "ivan123",
                "password123"
        );
    }

    private String createdUserJson() {
        return """
                {
                    "id": 1,
                    "name": "Ivan",
                    "surname": "Ivanov",
                    "birthDate": "2000-01-01",
                    "email": "ivan@example.com",
                    "active": true
                }
                """;
    }

    private RecordedRequest takeRequest(MockWebServer server) throws InterruptedException {
        RecordedRequest request = server.takeRequest(3, TimeUnit.SECONDS);
        assertNotNull(request, "Expected HTTP request was not received");
        return request;
    }
}
