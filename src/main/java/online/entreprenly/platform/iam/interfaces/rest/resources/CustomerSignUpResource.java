package online.entreprenly.platform.iam.interfaces.rest.resources;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerSignUpResource(
        @NotBlank @Email @Size(max = 120) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 20) String termsVersion,
        @Size(max = 80) String name,
        @Size(max = 80) String lastName,
        @Size(max = 40) String phone) {
}
