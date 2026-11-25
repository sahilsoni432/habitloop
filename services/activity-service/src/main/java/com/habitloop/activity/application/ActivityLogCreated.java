package com.habitloop.activity.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;

public record ActivityLogCreated(
        UUID tenantId,
        UUID userId,
        UUID activityId,
        UUID logId,
        ActivityLogStatus status,
        LocalDate loggedFor,
        Instant occurredAt,
        String timezone,
        ActivityLogSource source) {
}
