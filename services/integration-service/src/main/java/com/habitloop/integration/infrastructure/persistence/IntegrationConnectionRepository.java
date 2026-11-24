package com.habitloop.integration.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegrationConnectionRepository extends JpaRepository<IntegrationConnectionEntity, UUID> {

    List<IntegrationConnectionEntity> findAllByTenantIdAndUserIdOrderByCreatedAtDesc(UUID tenantId, UUID userId);

    Optional<IntegrationConnectionEntity> findByIdAndTenantIdAndUserIdAndRevokedAtIsNull(
            UUID id, UUID tenantId, UUID userId);

    Optional<IntegrationConnectionEntity> findByIdAndTenantId(UUID id, UUID tenantId);
}
