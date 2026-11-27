package com.habitloop.challenge.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChallengeParticipantRepository
        extends JpaRepository<ChallengeParticipantEntity, ChallengeParticipantKey> {

    boolean existsByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
            UUID challengeId, UUID userId, UUID tenantId);

    Optional<ChallengeParticipantEntity> findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
            UUID challengeId, UUID userId, UUID tenantId);

    Optional<ChallengeParticipantEntity> findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNotNull(
            UUID challengeId, UUID userId, UUID tenantId);

    List<ChallengeParticipantEntity> findAllByTenantIdAndIdChallengeIdAndLeftAtIsNullOrderByJoinedAtAsc(
            UUID tenantId, UUID challengeId);

    List<ChallengeParticipantEntity> findTop100ByPublishedAtIsNullAndJoinedAtBeforeOrderByJoinedAtAsc(
            Instant cutoff);

    List<ChallengeParticipantEntity> findTop100ByLeftPublishedAtIsNullAndLeftAtBeforeOrderByLeftAtAsc(
            Instant cutoff);

    @Modifying
    @Query(value = """
            INSERT INTO challenge_participants
                (tenant_id, challenge_id, user_id, activity_id, joined_at, published_at, left_at, left_published_at)
            VALUES
                (:tenantId, :challengeId, :userId, :activityId, :joinedAt, NULL, NULL, NULL)
            ON CONFLICT (challenge_id, user_id) DO UPDATE
            SET activity_id = EXCLUDED.activity_id,
                joined_at = GREATEST(:joinedAt, challenge_participants.left_at + INTERVAL '1 millisecond'),
                published_at = NULL,
                left_at = NULL,
                left_published_at = NULL
            WHERE challenge_participants.left_at IS NOT NULL
            """, nativeQuery = true)
    int startMembership(
            @Param("tenantId") UUID tenantId,
            @Param("challengeId") UUID challengeId,
            @Param("userId") UUID userId,
            @Param("activityId") UUID activityId,
            @Param("joinedAt") Instant joinedAt);

    @Modifying
    @Query(value = """
            UPDATE challenge_participants
            SET left_at = GREATEST(:leftAt, joined_at + INTERVAL '1 millisecond'),
                left_published_at = NULL
            WHERE challenge_id = :challengeId
              AND user_id = :userId
              AND tenant_id = :tenantId
              AND left_at IS NULL
            """, nativeQuery = true)
    int endMembership(
            @Param("challengeId") UUID challengeId,
            @Param("userId") UUID userId,
            @Param("tenantId") UUID tenantId,
            @Param("leftAt") Instant leftAt);

    @Modifying
    @Query(value = """
            UPDATE challenge_participants
            SET left_at = GREATEST(:leftAt, joined_at + INTERVAL '1 millisecond'),
                left_published_at = NULL
            WHERE challenge_id = :challengeId
              AND tenant_id = :tenantId
              AND left_at IS NULL
            """, nativeQuery = true)
    int endAllMemberships(
            @Param("challengeId") UUID challengeId,
            @Param("tenantId") UUID tenantId,
            @Param("leftAt") Instant leftAt);

    @Modifying
    @Query("""
            update ChallengeParticipantEntity p
            set p.publishedAt = :publishedAt
            where p.tenantId = :tenantId
              and p.id.challengeId = :challengeId
              and p.id.userId = :userId
              and p.joinedAt = :joinedAt
              and p.publishedAt is null
            """)
    int markJoinedPublished(
            @Param("tenantId") UUID tenantId,
            @Param("challengeId") UUID challengeId,
            @Param("userId") UUID userId,
            @Param("joinedAt") Instant joinedAt,
            @Param("publishedAt") Instant publishedAt);

    @Modifying
    @Query("""
            update ChallengeParticipantEntity p
            set p.leftPublishedAt = :publishedAt
            where p.tenantId = :tenantId
              and p.id.challengeId = :challengeId
              and p.id.userId = :userId
              and p.leftAt = :leftAt
              and p.leftPublishedAt is null
            """)
    int markLeftPublished(
            @Param("tenantId") UUID tenantId,
            @Param("challengeId") UUID challengeId,
            @Param("userId") UUID userId,
            @Param("leftAt") Instant leftAt,
            @Param("publishedAt") Instant publishedAt);
}
