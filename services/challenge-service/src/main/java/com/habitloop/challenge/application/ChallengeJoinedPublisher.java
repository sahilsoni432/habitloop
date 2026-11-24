package com.habitloop.challenge.application;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import org.springframework.stereotype.Component;

@Component
public class ChallengeJoinedPublisher {

    private final DomainEventPublisher domainEventPublisher;

    public ChallengeJoinedPublisher(DomainEventPublisher domainEventPublisher) {
        this.domainEventPublisher = domainEventPublisher;
    }

    public void publish(ChallengeJoined event) {
        UUID eventId = UUID.nameUUIDFromBytes(
                (event.challengeId() + ":" + event.userId() + ":" + event.joinedAt().toEpochMilli())
                        .getBytes(StandardCharsets.UTF_8));
        domainEventPublisher.publish(new EventEnvelope(
                eventId,
                "ChallengeJoined",
                1,
                event.tenantId(),
                event.userId().toString(),
                Instant.now(),
                "habitloop.challenge",
                new ChallengeJoinedPayload(event.challengeId(), event.activityId())));
    }
}
