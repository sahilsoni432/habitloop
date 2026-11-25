package com.habitloop.recommendation.application;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.recommendation.domain.RecommendationStatus;
import com.habitloop.recommendation.domain.RecommendationType;

public record RecommendationResponse(
        UUID id,
        UUID activityId,
        RecommendationType type,
        ProposedSchedule proposed,
        String reason,
        double confidence,
        String source,
        RecommendationStatus status,
        Instant createdAt,
        Instant decidedAt) {
}
