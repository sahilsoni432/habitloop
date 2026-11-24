package com.habitloop.challenge.application;

import java.util.UUID;

public record ChallengeJoinedPayload(UUID challengeId, UUID activityId) {
}
