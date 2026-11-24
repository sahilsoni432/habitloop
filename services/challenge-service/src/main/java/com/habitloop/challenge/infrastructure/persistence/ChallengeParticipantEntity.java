package com.habitloop.challenge.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "challenge_participants")
public class ChallengeParticipantEntity {

    @EmbeddedId
    private ChallengeParticipantKey id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "activity_id", nullable = false)
    private UUID activityId;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    @Column(name = "left_published_at")
    private Instant leftPublishedAt;

    protected ChallengeParticipantEntity() {
    }

    public ChallengeParticipantEntity(
            UUID tenantId,
            UUID challengeId,
            UUID userId,
            UUID activityId,
            Instant joinedAt,
            Instant publishedAt) {
        this.id = new ChallengeParticipantKey(challengeId, userId);
        this.tenantId = tenantId;
        this.activityId = activityId;
        this.joinedAt = joinedAt;
        this.publishedAt = publishedAt;
    }

    public UUID getChallengeId() {
        return id.getChallengeId();
    }

    public UUID getUserId() {
        return id.getUserId();
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getLeftAt() {
        return leftAt;
    }

    public Instant getLeftPublishedAt() {
        return leftPublishedAt;
    }

}
