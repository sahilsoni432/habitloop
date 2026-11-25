package com.habitloop.activity.infrastructure.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "activity_logs")
public class ActivityLogEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "activity_id", nullable = false)
    private UUID activityId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ActivityLogStatus status;

    @Column(name = "logged_for", nullable = false)
    private LocalDate loggedFor;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(nullable = false, length = 100)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ActivityLogSource source;

    @Column(name = "idempotency_key", nullable = false, length = 207)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected ActivityLogEntity() {
    }

    public ActivityLogEntity(
            UUID tenantId,
            UUID activityId,
            UUID userId,
            ActivityLogStatus status,
            LocalDate loggedFor,
            Instant occurredAt,
            String timezone,
            ActivityLogSource source,
            String idempotencyKey) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.activityId = activityId;
        this.userId = userId;
        this.status = status;
        this.loggedFor = loggedFor;
        this.occurredAt = occurredAt;
        this.timezone = timezone;
        this.source = source;
        this.idempotencyKey = idempotencyKey;
    }

    @PrePersist
    void initializeTimestamp() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public UUID getUserId() {
        return userId;
    }

    public ActivityLogStatus getStatus() {
        return status;
    }

    public LocalDate getLoggedFor() {
        return loggedFor;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getTimezone() {
        return timezone;
    }

    public ActivityLogSource getSource() {
        return source;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void markPublished(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }
}
