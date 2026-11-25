package com.habitloop.recommendation.infrastructure.persistence;

import java.sql.Timestamp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RecommendationInsertRepositoryImpl implements RecommendationInsertRepository {

    private static final String INSERT_PENDING = """
            INSERT INTO recommendations (
                id, tenant_id, user_id, activity_id, type, proposed, reason, confidence, status, created_at
            )
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, 'PENDING', ?)
            ON CONFLICT (tenant_id, user_id, activity_id, type)
                WHERE status = 'PENDING'
            DO NOTHING
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public RecommendationInsertRepositoryImpl(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public int insertPendingIfAbsent(RecommendationEntity recommendation) {
        String proposed;
        try {
            proposed = objectMapper.writeValueAsString(recommendation.getProposed());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize a proposed recommendation schedule.", exception);
        }
        return jdbcTemplate.update(
                INSERT_PENDING,
                recommendation.getId(),
                recommendation.getTenantId(),
                recommendation.getUserId(),
                recommendation.getActivityId(),
                recommendation.getType().name(),
                proposed,
                recommendation.getReason(),
                recommendation.getConfidence(),
                Timestamp.from(recommendation.getCreatedAt()));
    }
}
