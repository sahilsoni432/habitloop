package com.habitloop.recommendation.application;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.recommendation.domain.RecommendationStatus;
import com.habitloop.recommendation.infrastructure.persistence.RecommendationEntity;
import com.habitloop.recommendation.infrastructure.persistence.RecommendationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RecommendationService {

    private final RecommendationRepository repository;
    private final ActivityServiceClient activityClient;
    private final AnalyticsServiceClient analyticsClient;
    private final RecommendationRules rules;
    private final RecommendationExplainer explainer;

    public RecommendationService(
            RecommendationRepository repository,
            ActivityServiceClient activityClient,
            AnalyticsServiceClient analyticsClient,
            RecommendationRules rules,
            RecommendationExplainer explainer) {
        this.repository = repository;
        this.activityClient = activityClient;
        this.analyticsClient = analyticsClient;
        this.rules = rules;
        this.explainer = explainer;
    }

    @Transactional
    public List<RecommendationResponse> refresh(
            UUID tenantId, UUID userId, String accessToken) {
        List<ActivityData> activities = activityClient.activities(accessToken);
        Map<UUID, ActivitySummary> summaries = new HashMap<>();
        for (ActivitySummary summary : analyticsClient.summaries(accessToken)) {
            summaries.put(summary.activityId(), summary);
        }

        Instant dismissedAfter = Instant.now().minus(7, ChronoUnit.DAYS);
        List<RecommendationResponse> refreshed = new ArrayList<>();
        for (ActivityData activity : activities) {
            if (!"ACTIVE".equals(activity.status())) {
                continue;
            }
            Optional<ActivityTiming> timing = analyticsClient.timing(activity.id(), accessToken);
            for (RuleRecommendation rule : rules.evaluate(activity, summaries.get(activity.id()), timing.orElse(null))) {
                RuleRecommendation recommendation = explainer.explain(rule);
                if (repository.existsByTenantIdAndUserIdAndActivityIdAndTypeAndStatusAndDecidedAtAfter(
                                tenantId,
                                userId,
                                activity.id(),
                                recommendation.type(),
                                RecommendationStatus.DISMISSED,
                                dismissedAfter)) {
                    continue;
                }
                RecommendationEntity candidate = new RecommendationEntity(
                        tenantId,
                        userId,
                        activity.id(),
                        recommendation.type(),
                        recommendation.proposed(),
                        recommendation.reason(),
                        recommendation.confidence());
                int inserted = repository.insertPendingIfAbsent(candidate);
                Optional<RecommendationEntity> pending = repository.findPendingForUpdate(
                        tenantId,
                        userId,
                        activity.id(),
                        recommendation.type(),
                        RecommendationStatus.PENDING);
                if (pending.isPresent()) {
                    RecommendationEntity entity = pending.get();
                    if (inserted == 0 && !Objects.equals(entity.getProposed(), recommendation.proposed())) {
                        entity.refresh(
                                recommendation.proposed(), recommendation.reason(), recommendation.confidence());
                    }
                    refreshed.add(toResponse(entity));
                }
            }
        }
        return List.copyOf(refreshed);
    }

    @Transactional(readOnly = true)
    public List<RecommendationResponse> list(UUID tenantId, UUID userId) {
        return repository.findAllByTenantIdAndUserIdOrderByCreatedAtDesc(tenantId, userId).stream()
                .map(RecommendationService::toResponse)
                .toList();
    }

    @Transactional
    public RecommendationResponse accept(UUID tenantId, UUID userId, String recommendationId, String accessToken) {
        RecommendationEntity recommendation = findForUpdate(tenantId, userId, recommendationId);
        if (recommendation.getStatus() == RecommendationStatus.ACCEPTED) {
            return toResponse(recommendation);
        }
        if (recommendation.getStatus() != RecommendationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dismissed recommendations cannot be accepted.");
        }

        activityClient.updateSchedule(recommendation.getActivityId(), recommendation.getProposed(), accessToken);
        recommendation.decide(RecommendationStatus.ACCEPTED);
        return toResponse(recommendation);
    }

    @Transactional
    public RecommendationResponse dismiss(UUID tenantId, UUID userId, String recommendationId) {
        RecommendationEntity recommendation = findForUpdate(tenantId, userId, recommendationId);
        if (recommendation.getStatus() == RecommendationStatus.DISMISSED) {
            return toResponse(recommendation);
        }
        if (recommendation.getStatus() != RecommendationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Accepted recommendations cannot be dismissed.");
        }
        recommendation.decide(RecommendationStatus.DISMISSED);
        return toResponse(recommendation);
    }

    private RecommendationEntity findForUpdate(UUID tenantId, UUID userId, String recommendationId) {
        UUID id;
        try {
            id = UUID.fromString(recommendationId);
        } catch (IllegalArgumentException exception) {
            throw notFound();
        }
        return repository.findForUpdate(id, tenantId, userId).orElseThrow(RecommendationService::notFound);
    }

    private static RecommendationResponse toResponse(RecommendationEntity entity) {
        return new RecommendationResponse(
                entity.getId(),
                entity.getActivityId(),
                entity.getType(),
                entity.getProposed(),
                entity.getReason(),
                entity.getConfidence(),
                "RULES",
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getDecidedAt());
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation not found.");
    }
}
