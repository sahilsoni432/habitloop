package com.habitloop.recommendation.infrastructure.persistence;

public interface RecommendationInsertRepository {

    int insertPendingIfAbsent(RecommendationEntity recommendation);
}
