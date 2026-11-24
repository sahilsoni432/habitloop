package com.habitloop.challenge.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.habitloop.challenge.domain.ChallengeVisibility;

public record ChallengeResponse(
        UUID id,
        UUID tenantId,
        UUID ownerId,
        String name,
        String description,
        ChallengeVisibility visibility,
        LocalDate startDate,
        LocalDate endDate,
        Instant createdAt) {
}
