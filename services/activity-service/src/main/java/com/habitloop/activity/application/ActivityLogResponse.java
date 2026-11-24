package com.habitloop.activity.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;

public record ActivityLogResponse(
        UUID id,
        UUID tenantId,
        UUID activityId,
        UUID userId,
        ActivityLogStatus status,
        LocalDate loggedFor,
        ActivityLogSource source,
        String idempotencyKey,
        Instant createdAt) {
}
