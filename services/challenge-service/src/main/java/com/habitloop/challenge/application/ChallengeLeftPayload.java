package com.habitloop.challenge.application;

import java.util.UUID;

public record ChallengeLeftPayload(UUID challengeId, UUID activityId) {
}
