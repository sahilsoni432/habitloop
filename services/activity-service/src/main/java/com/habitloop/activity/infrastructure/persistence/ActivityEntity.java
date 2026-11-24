package com.habitloop.activity.infrastructure.persistence;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityFrequency;
import com.habitloop.activity.domain.ActivityStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "activities")
public class ActivityEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ActivityFrequency frequency;

    @Column(name = "days_of_week", nullable = false, length = 20)
    private String daysOfWeek;

    @Column(name = "preferred_time", nullable = false)
    private LocalTime preferredTime;

    @Column(nullable = false, length = 100)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ActivityStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected ActivityEntity() {
    }

    public ActivityEntity(
            UUID tenantId,
            UUID userId,
            String name,
            String description,
            ActivityFrequency frequency,
            String daysOfWeek,
            LocalTime preferredTime,
            String timezone) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.userId = userId;
        this.name = name;
        this.description = description;
        this.frequency = frequency;
        this.daysOfWeek = daysOfWeek;
        this.preferredTime = preferredTime;
        this.timezone = timezone;
        this.status = ActivityStatus.ACTIVE;
    }

    @PrePersist
    void initializeTimestamps() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void updateTimestamp() {
        this.updatedAt = Instant.now();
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

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public ActivityFrequency getFrequency() {
        return frequency;
    }

    public String getDaysOfWeek() {
        return daysOfWeek;
    }

    public LocalTime getPreferredTime() {
        return preferredTime;
    }

    public String getTimezone() {
        return timezone;
    }

    public ActivityStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void update(
            String name,
            String description,
            ActivityFrequency frequency,
            String daysOfWeek,
            LocalTime preferredTime,
            String timezone) {
        this.name = name;
        this.description = description;
        updateSchedule(frequency, daysOfWeek, preferredTime, timezone);
    }

    public void updateSchedule(
            ActivityFrequency frequency, String daysOfWeek, LocalTime preferredTime, String timezone) {
        this.frequency = frequency;
        this.daysOfWeek = daysOfWeek;
        this.preferredTime = preferredTime;
        this.timezone = timezone;
    }

    public void complete() {
        this.status = ActivityStatus.COMPLETED;
    }

    public void softDelete() {
        this.deletedAt = Instant.now();
    }
}
