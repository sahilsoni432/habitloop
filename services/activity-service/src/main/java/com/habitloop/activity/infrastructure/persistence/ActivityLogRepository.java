package com.habitloop.activity.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityLogRepository extends JpaRepository<ActivityLogEntity, UUID> {

    Optional<ActivityLogEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    List<ActivityLogEntity> findAllByTenantIdAndActivityIdAndUserIdOrderByLoggedForDescCreatedAtDesc(
            UUID tenantId, UUID activityId, UUID userId);

    List<ActivityLogEntity> findTop100ByPublishedAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(
            Instant cutoff);
}
