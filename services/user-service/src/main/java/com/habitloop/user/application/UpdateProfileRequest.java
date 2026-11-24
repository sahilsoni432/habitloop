package com.habitloop.user.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 120) String displayName,
        @NotBlank @Size(max = 100) String timezone) {
}
