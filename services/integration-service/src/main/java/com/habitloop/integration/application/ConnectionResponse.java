package com.habitloop.integration.application;

import com.habitloop.integration.domain.IntegrationProvider;
import java.time.Instant;
import java.util.UUID;

public record ConnectionResponse(
        UUID id, IntegrationProvider provider, UUID activityId, Instant createdAt, Instant revokedAt) {
}
