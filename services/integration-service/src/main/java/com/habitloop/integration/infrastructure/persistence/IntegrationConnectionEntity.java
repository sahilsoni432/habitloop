package com.habitloop.integration.infrastructure.persistence;

import com.habitloop.integration.domain.IntegrationProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "integration_connections")
public class IntegrationConnectionEntity {

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;
    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IntegrationProvider provider;
    @Column(name = "activity_id", nullable = false)
    private UUID activityId;
    @Column(name = "ingest_key_hash", nullable = false)
    private byte[] ingestKeyHash;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected IntegrationConnectionEntity() {
    }

    public IntegrationConnectionEntity(
            UUID tenantId, UUID userId, IntegrationProvider provider, UUID activityId, byte[] ingestKeyHash) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.userId = userId;
        this.provider = provider;
        this.activityId = activityId;
        this.ingestKeyHash = ingestKeyHash.clone();
    }

    @PrePersist
    void initializeTimestamp() {
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public IntegrationProvider getProvider() { return provider; }
    public UUID getActivityId() { return activityId; }
    public byte[] getIngestKeyHash() { return ingestKeyHash.clone(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRevokedAt() { return revokedAt; }

    public void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
        }
    }
}
