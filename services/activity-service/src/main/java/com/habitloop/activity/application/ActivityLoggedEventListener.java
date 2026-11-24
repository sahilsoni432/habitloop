package com.habitloop.activity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

@Component
public class ActivityLoggedEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActivityLoggedEventListener.class);

    private final ActivityLoggedPublisher activityLoggedPublisher;
    private final ActivityLogPublicationMarker publicationMarker;

    public ActivityLoggedEventListener(
            ActivityLoggedPublisher activityLoggedPublisher,
            ActivityLogPublicationMarker publicationMarker) {
        this.activityLoggedPublisher = activityLoggedPublisher;
        this.publicationMarker = publicationMarker;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishActivityLogged(ActivityLogCreated event) {
        try {
            activityLoggedPublisher.publish(event);
            publicationMarker.markPublished(event.logId());
        } catch (RuntimeException exception) {
            LOGGER.warn(
                    "Failed to publish ActivityLogged for logId={} tenantId={}",
                    event.logId(),
                    event.tenantId(),
                    exception);
        }
    }
}
