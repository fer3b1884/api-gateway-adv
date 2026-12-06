package by.shved.apigatewayadv.config.property;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "services")
public record ServiceProperty(
        @Valid
        @NotNull
        Service user,

        @Valid
        @NotNull
        Service authentication
) {
    public record Service(
            @NotBlank(message = "Service base URL must not be blank")
            String baseUrl
    ) {
    }
}
