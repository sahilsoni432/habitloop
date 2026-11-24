package com.habitloop.challenge.application;

import java.time.Instant;

public record ChallengeInviteResponse(String code, Instant expiresAt) {
}
