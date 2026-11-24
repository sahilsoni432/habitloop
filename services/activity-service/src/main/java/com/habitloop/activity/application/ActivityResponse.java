package com.habitloop.activity.application;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityFrequency;
import com.habitloop.activity.domain.ActivityStatus;

public record ActivityResponse(
        UUID id,
        UUID tenantId,
        UUID userId,
        String name,
        String description,
        ActivityFrequency frequency,
        List<Integer> daysOfWeek,
        LocalTime preferredTime,
        String timezone,
        ActivityStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
