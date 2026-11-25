package com.habitloop.recommendation.application;

import com.habitloop.recommendation.domain.RecommendationType;

public record RuleRecommendation(
        RecommendationType type,
        ProposedSchedule proposed,
        String reason,
        double confidence,
        String source) {
}
