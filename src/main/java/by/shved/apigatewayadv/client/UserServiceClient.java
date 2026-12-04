package by.shved.apigatewayadv.client;

import by.shved.apigatewayadv.config.property.InternalSecurityProperties;
import by.shved.apigatewayadv.dto.user.UserRequest;
import by.shved.apigatewayadv.dto.user.UserResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class UserServiceClient {
    private static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";
    private final WebClient userWebClient;
    private final InternalSecurityProperties properties;

    public UserServiceClient(
            @Qualifier("userWebClient") WebClient userWebClient,
            InternalSecurityProperties properties) {
        this.userWebClient = userWebClient;
        this.properties = properties;
    }

    public Mono<UserResponse> createUser(UserRequest request) {
        return userWebClient.post()
                .uri("/api/v1/users")
                .header(INTERNAL_SECRET_HEADER, properties.secret())
                .bodyValue(request)
                .retrieve()
                .bodyToMono(UserResponse.class);
    }

    public Mono<Void> deleteUser(Long userId) {
        return userWebClient.delete()
                .uri("/api/v1/users/{id}", userId)
                .header(INTERNAL_SECRET_HEADER, properties.secret())
                .retrieve()
                .bodyToMono(Void.class);
    }

    public Mono<Boolean> isUserActive(Long userId) {
        return userWebClient.get()
                .uri("/api/v1/users/{id}/active", userId)
                .header(INTERNAL_SECRET_HEADER, properties.secret())
                .retrieve()
                .bodyToMono(Boolean.class);
    }
}
