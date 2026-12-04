package by.shved.apigatewayadv.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UserCredentialsRequest(
        @NotNull(message = "User ID must not be null")
        @Positive(message = "User ID must be positive")
        Long userId,

        @NotBlank(message = "Login must not be blank")
        @Size(min = 3, max = 100, message = "Login must be between 3 and 100 characters")
        String login,

        @NotBlank(message = "Password must not be blank")
        @Size(min = 3, max = 72)
        String password
) {
}

