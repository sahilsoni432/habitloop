package com.habitloop.activity.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import com.habitloop.activity.infrastructure.persistence.ActivityLogEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityLogWriter {

    private final ActivityLogRepository activityLogRepository;
    private final ApplicationEventPublisher applicationEventPublisher;

    public ActivityLogWriter(
            ActivityLogRepository activityLogRepository,
            ApplicationEventPublisher applicationEventPublisher) {
        this.activityLogRepository = activityLogRepository;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ActivityLogResponse create(
            UUID tenantId,
            UUID userId,
            UUID activityId,
            ActivityLogStatus status,
            LocalDate loggedFor,
            Instant occurredAt,
            String timezone,
            ActivityLogSource source,
            String idempotencyKey) {
        Instant persistedOccurredAt = occurredAt.truncatedTo(ChronoUnit.MICROS);
        ActivityLogEntity log = activityLogRepository.saveAndFlush(new ActivityLogEntity(
                tenantId, activityId, userId, status, loggedFor, persistedOccurredAt, timezone, source, idempotencyKey));
        applicationEventPublisher.publishEvent(new ActivityLogCreated(
                log.getTenantId(),
                log.getUserId(),
                log.getActivityId(),
                log.getId(),
                log.getStatus(),
                log.getLoggedFor(),
                log.getOccurredAt(),
                log.getTimezone(),
                log.getSource()));
        return ActivityService.toResponse(log);
    }
}
