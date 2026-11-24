package com.habitloop.user.application;

import java.time.Instant;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        UUID tenantId,
        String email,
        String displayName,
        String timezone,
        Instant createdAt) {
}
