package com.habitloop.challenge.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ChallengeJoinedEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChallengeJoinedEventListener.class);

    private final ChallengeJoinedPublisher challengeJoinedPublisher;
    private final ChallengePublicationMarker publicationMarker;

    public ChallengeJoinedEventListener(
            ChallengeJoinedPublisher challengeJoinedPublisher, ChallengePublicationMarker publicationMarker) {
        this.challengeJoinedPublisher = challengeJoinedPublisher;
        this.publicationMarker = publicationMarker;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishChallengeJoined(ChallengeJoined event) {
        try {
            challengeJoinedPublisher.publish(event);
            publicationMarker.markJoinedPublished(
                    event.tenantId(), event.challengeId(), event.userId(), event.joinedAt());
        } catch (RuntimeException exception) {
            LOGGER.warn(
                    "Failed to publish ChallengeJoined for challengeId={} tenantId={} userId={} joinedAt={}",
                    event.challengeId(),
                    event.tenantId(),
                    event.userId(),
                    event.joinedAt(),
                    exception);
        }
    }
}
