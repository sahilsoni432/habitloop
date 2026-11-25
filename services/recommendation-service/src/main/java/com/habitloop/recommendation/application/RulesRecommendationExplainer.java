package com.habitloop.recommendation.application;

import org.springframework.stereotype.Component;

@Component
public class RulesRecommendationExplainer implements RecommendationExplainer {

    @Override
    public RuleRecommendation explain(RuleRecommendation recommendation) {
        return recommendation;
    }
}
