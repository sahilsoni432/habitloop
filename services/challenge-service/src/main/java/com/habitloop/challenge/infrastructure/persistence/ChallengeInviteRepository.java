package com.habitloop.challenge.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChallengeInviteRepository extends JpaRepository<ChallengeInviteEntity, UUID> {

    Optional<ChallengeInviteEntity> findByTenantIdAndCode(UUID tenantId, String code);
}
