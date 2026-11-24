package com.habitloop.challenge.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ChallengeLeftEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChallengeLeftEventListener.class);

    private final ChallengeLeftPublisher challengeLeftPublisher;
    private final ChallengePublicationMarker publicationMarker;

    public ChallengeLeftEventListener(
            ChallengeLeftPublisher challengeLeftPublisher, ChallengePublicationMarker publicationMarker) {
        this.challengeLeftPublisher = challengeLeftPublisher;
        this.publicationMarker = publicationMarker;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishChallengeLeft(ChallengeLeft event) {
        try {
            challengeLeftPublisher.publish(event);
            publicationMarker.markLeftPublished(
                    event.tenantId(), event.challengeId(), event.userId(), event.leftAt());
        } catch (RuntimeException exception) {
            LOGGER.warn(
                    "Failed to publish ChallengeLeft for challengeId={} tenantId={} userId={} leftAt={}",
                    event.challengeId(),
                    event.tenantId(),
                    event.userId(),
                    event.leftAt(),
                    exception);
        }
    }
}
