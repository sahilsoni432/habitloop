package com.habitloop.challenge.application;

import java.time.Instant;
import java.util.UUID;

public record ChallengeParticipantResponse(UUID userId, UUID activityId, Instant joinedAt) {
}
