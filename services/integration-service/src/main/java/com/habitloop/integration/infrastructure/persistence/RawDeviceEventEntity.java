package com.habitloop.integration.infrastructure.persistence;

import com.habitloop.integration.domain.DeviceEventType;
import com.habitloop.integration.domain.IntegrationProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "raw_device_events")
public class RawDeviceEventEntity {

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;
    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @Column(name = "connection_id", nullable = false)
    private UUID connectionId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IntegrationProvider source;
    @Column(name = "external_event_id", nullable = false, length = 200)
    private String externalEventId;
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private DeviceEventType eventType;
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
    @Column(name = "value", nullable = false)
    private Integer value;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private com.fasterxml.jackson.databind.JsonNode payload;
    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;
    @Column(name = "published_at")
    private Instant publishedAt;

    protected RawDeviceEventEntity() {
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getConnectionId() { return connectionId; }
    public IntegrationProvider getSource() { return source; }
    public String getExternalEventId() { return externalEventId; }
    public DeviceEventType getEventType() { return eventType; }
    public Instant getOccurredAt() { return occurredAt; }
    public Integer getValue() { return value; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getPublishedAt() { return publishedAt; }

    public void markPublished(Instant at) {
        if (publishedAt == null) {
            publishedAt = at;
        }
    }
}
