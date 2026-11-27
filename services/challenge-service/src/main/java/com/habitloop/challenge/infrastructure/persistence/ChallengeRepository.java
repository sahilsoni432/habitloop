package com.habitloop.challenge.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.challenge.domain.ChallengeVisibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChallengeRepository extends JpaRepository<ChallengeEntity, UUID> {

    @Query("""
            select c from ChallengeEntity c
            where c.tenantId = :tenantId
              and c.deletedAt is null
              and (c.visibility = :publicVisibility
                   or exists (
                       select p from ChallengeParticipantEntity p
                       where p.id.challengeId = c.id
                         and p.tenantId = :tenantId
                         and p.id.userId = :userId
                         and p.leftAt is null
                   ))
            order by c.createdAt desc
            """)
    List<ChallengeEntity> findVisibleToUser(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("publicVisibility") ChallengeVisibility publicVisibility);

    Optional<ChallengeEntity> findByIdAndTenantIdAndDeletedAtIsNull(UUID id, UUID tenantId);
}
