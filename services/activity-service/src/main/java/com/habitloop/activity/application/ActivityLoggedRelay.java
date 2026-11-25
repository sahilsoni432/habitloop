package com.habitloop.activity.application;

import java.time.Instant;
import java.util.List;

import com.habitloop.activity.infrastructure.persistence.ActivityLogEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ActivityLoggedRelay {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActivityLoggedRelay.class);

    private final ActivityLogRepository activityLogRepository;
    private final ActivityLoggedPublisher activityLoggedPublisher;
    private final ActivityLogPublicationMarker publicationMarker;

    public ActivityLoggedRelay(
            ActivityLogRepository activityLogRepository,
            ActivityLoggedPublisher activityLoggedPublisher,
            ActivityLogPublicationMarker publicationMarker) {
        this.activityLogRepository = activityLogRepository;
        this.activityLoggedPublisher = activityLoggedPublisher;
        this.publicationMarker = publicationMarker;
    }

    @Scheduled(fixedDelay = 30_000)
    public void relayUnpublishedLogs() {
        List<ActivityLogEntity> unpublishedLogs = activityLogRepository
                .findTop100ByPublishedAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(Instant.now().minusSeconds(30));
        for (ActivityLogEntity log : unpublishedLogs) {
            try {
                activityLoggedPublisher.publish(new ActivityLogCreated(
                        log.getTenantId(),
                        log.getUserId(),
                        log.getActivityId(),
                        log.getId(),
                        log.getStatus(),
                        log.getLoggedFor(),
                        log.getOccurredAt(),
                        log.getTimezone(),
                        log.getSource()));
                publicationMarker.markPublished(log.getId());
            } catch (RuntimeException exception) {
                LOGGER.warn(
                        "Failed to relay ActivityLogged for logId={} tenantId={}",
                        log.getId(),
                        log.getTenantId(),
                        exception);
            }
        }
    }
}
