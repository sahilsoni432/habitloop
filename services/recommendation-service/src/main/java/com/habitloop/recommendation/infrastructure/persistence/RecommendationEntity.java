package com.habitloop.recommendation.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.recommendation.application.ProposedSchedule;
import com.habitloop.recommendation.domain.RecommendationStatus;
import com.habitloop.recommendation.domain.RecommendationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "recommendations")
public class RecommendationEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "activity_id", nullable = false)
    private UUID activityId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecommendationType type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private ProposedSchedule proposed;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(nullable = false)
    private double confidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecommendationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected RecommendationEntity() {}

    public RecommendationEntity(
            UUID tenantId,
            UUID userId,
            UUID activityId,
            RecommendationType type,
            ProposedSchedule proposed,
            String reason,
            double confidence) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.userId = userId;
        this.activityId = activityId;
        this.type = type;
        this.proposed = proposed;
        this.reason = reason;
        this.confidence = confidence;
        this.status = RecommendationStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public void decide(RecommendationStatus newStatus) {
        this.status = newStatus;
        this.decidedAt = Instant.now();
    }

    public void refresh(ProposedSchedule newProposed, String newReason, double newConfidence) {
        this.proposed = newProposed;
        this.reason = newReason;
        this.confidence = newConfidence;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public RecommendationType getType() {
        return type;
    }

    public ProposedSchedule getProposed() {
        return proposed;
    }

    public String getReason() {
        return reason;
    }

    public double getConfidence() {
        return confidence;
    }

    public RecommendationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
