package com.habitloop.activity.application;

import java.time.Instant;

import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import org.springframework.stereotype.Component;

@Component
public class ActivityLoggedPublisher {

    private final DomainEventPublisher domainEventPublisher;

    public ActivityLoggedPublisher(DomainEventPublisher domainEventPublisher) {
        this.domainEventPublisher = domainEventPublisher;
    }

    public void publish(ActivityLogCreated event) {
        ActivityLoggedPayload payload = new ActivityLoggedPayload(
                event.activityId(),
                event.logId(),
                event.status(),
                event.loggedFor(),
                event.occurredAt(),
                event.timezone(),
                event.source());
        domainEventPublisher.publish(new EventEnvelope(
                event.logId(),
                "ActivityLogged",
                1,
                event.tenantId(),
                event.userId().toString(),
                Instant.now(),
                "habitloop.activity",
                payload));
    }
}
