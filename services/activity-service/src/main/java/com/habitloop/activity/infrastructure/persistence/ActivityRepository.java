package com.habitloop.activity.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<ActivityEntity, UUID> {

    Optional<ActivityEntity> findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
            UUID id, UUID tenantId, UUID userId);

    List<ActivityEntity> findAllByTenantIdAndUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID tenantId, UUID userId);
}
