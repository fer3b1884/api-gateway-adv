package by.shved.apigatewayadv.dto.login;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Login must not be blank")
        @Size(min=3, max = 100, message = "Login must be between 3 and 100 characters")
        String login,

        @NotBlank(message = "Password must not be blank")
        @Size(min = 3, max = 72)
        String password
) {
}
