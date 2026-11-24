package com.habitloop.challenge.application;

import java.time.Instant;
import java.util.UUID;

public record ChallengeJoined(
        UUID tenantId, UUID userId, UUID challengeId, UUID activityId, Instant joinedAt) {
}
