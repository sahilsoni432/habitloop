package com.habitloop.integration.infrastructure.persistence;

import com.habitloop.integration.domain.IntegrationProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RawDeviceEventRepository extends JpaRepository<RawDeviceEventEntity, UUID> {

    Optional<RawDeviceEventEntity> findByTenantIdAndSourceAndExternalEventId(
            UUID tenantId, IntegrationProvider source, String externalEventId);

    List<RawDeviceEventEntity> findTop100ByPublishedAtIsNullAndReceivedAtBeforeOrderByReceivedAtAsc(
            Instant receivedBefore);

    @Modifying
    @Query(value = """
            INSERT INTO raw_device_events
                (id, tenant_id, user_id, connection_id, source, external_event_id,
                 event_type, occurred_at, value, payload, received_at)
            VALUES
                (:id, :tenantId, :userId, :connectionId, :source, :externalEventId,
                 :eventType, :occurredAt, :value, CAST(:payload AS jsonb), CURRENT_TIMESTAMP)
            ON CONFLICT (tenant_id, source, external_event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("connectionId") UUID connectionId,
            @Param("source") String source,
            @Param("externalEventId") String externalEventId,
            @Param("eventType") String eventType,
            @Param("occurredAt") Instant occurredAt,
            @Param("value") Integer value,
            @Param("payload") String payload);
}
