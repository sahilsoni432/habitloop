package com.habitloop.challenge.application;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import org.springframework.stereotype.Component;

@Component
public class ChallengeLeftPublisher {

    private final DomainEventPublisher domainEventPublisher;

    public ChallengeLeftPublisher(DomainEventPublisher domainEventPublisher) {
        this.domainEventPublisher = domainEventPublisher;
    }

    public void publish(ChallengeLeft event) {
        UUID eventId = UUID.nameUUIDFromBytes(
                (event.challengeId() + ":" + event.userId() + ":left:" + event.leftAt().toEpochMilli())
                        .getBytes(StandardCharsets.UTF_8));
        domainEventPublisher.publish(new EventEnvelope(
                eventId,
                "ChallengeLeft",
                1,
                event.tenantId(),
                event.userId().toString(),
                Instant.now(),
                "habitloop.challenge",
                new ChallengeLeftPayload(event.challengeId(), event.activityId())));
    }
}
