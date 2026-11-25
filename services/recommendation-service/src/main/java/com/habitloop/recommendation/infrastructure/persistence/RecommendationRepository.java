package com.habitloop.recommendation.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.recommendation.domain.RecommendationStatus;
import com.habitloop.recommendation.domain.RecommendationType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecommendationRepository
        extends JpaRepository<RecommendationEntity, UUID>, RecommendationInsertRepository {

    List<RecommendationEntity> findAllByTenantIdAndUserIdOrderByCreatedAtDesc(UUID tenantId, UUID userId);

    boolean existsByTenantIdAndUserIdAndActivityIdAndTypeAndStatus(
            UUID tenantId,
            UUID userId,
            UUID activityId,
            RecommendationType type,
            RecommendationStatus status);

    boolean existsByTenantIdAndUserIdAndActivityIdAndTypeAndStatusAndDecidedAtAfter(
            UUID tenantId,
            UUID userId,
            UUID activityId,
            RecommendationType type,
            RecommendationStatus status,
            Instant after);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select recommendation from RecommendationEntity recommendation
            where recommendation.tenantId = :tenantId
              and recommendation.userId = :userId
              and recommendation.activityId = :activityId
              and recommendation.type = :type
              and recommendation.status = :status
            """)
    Optional<RecommendationEntity> findPendingForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("activityId") UUID activityId,
            @Param("type") RecommendationType type,
            @Param("status") RecommendationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select recommendation from RecommendationEntity recommendation
            where recommendation.id = :id
              and recommendation.tenantId = :tenantId
              and recommendation.userId = :userId
            """)
    Optional<RecommendationEntity> findForUpdate(
            @Param("id") UUID id, @Param("tenantId") UUID tenantId, @Param("userId") UUID userId);

    Optional<RecommendationEntity> findByIdAndTenantIdAndUserId(UUID id, UUID tenantId, UUID userId);
}
