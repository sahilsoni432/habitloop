package com.habitloop.user.application;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Pattern(regexp = "^[a-z0-9-]{3,100}$") String tenantSlug,
        @NotBlank @Email @Size(max = 320) String email,
        @NotBlank @Size(max = 72) String password) {
}
