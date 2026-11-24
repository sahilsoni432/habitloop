package com.habitloop.challenge.application;

import jakarta.validation.constraints.NotBlank;

public record JoinChallengeRequest(@NotBlank String activityId) {
}
