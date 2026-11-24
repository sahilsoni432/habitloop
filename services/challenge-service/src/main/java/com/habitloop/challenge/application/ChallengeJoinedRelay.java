package com.habitloop.challenge.application;

import java.time.Instant;
import java.util.List;

import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ChallengeJoinedRelay {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChallengeJoinedRelay.class);

    private final ChallengeParticipantRepository participantRepository;
    private final ChallengeJoinedPublisher challengeJoinedPublisher;
    private final ChallengeLeftPublisher challengeLeftPublisher;
    private final ChallengePublicationMarker publicationMarker;

    public ChallengeJoinedRelay(
            ChallengeParticipantRepository participantRepository,
            ChallengeJoinedPublisher challengeJoinedPublisher,
            ChallengeLeftPublisher challengeLeftPublisher,
            ChallengePublicationMarker publicationMarker) {
        this.participantRepository = participantRepository;
        this.challengeJoinedPublisher = challengeJoinedPublisher;
        this.challengeLeftPublisher = challengeLeftPublisher;
        this.publicationMarker = publicationMarker;
    }

    @Scheduled(fixedDelay = 30_000)
    public void relayUnpublishedJoins() {
        List<ChallengeParticipantEntity> unpublishedJoins = participantRepository
                .findTop100ByPublishedAtIsNullAndJoinedAtBeforeOrderByJoinedAtAsc(
                        Instant.now().minusSeconds(30));
        for (ChallengeParticipantEntity participant : unpublishedJoins) {
            ChallengeJoined event = new ChallengeJoined(
                    participant.getTenantId(),
                    participant.getUserId(),
                    participant.getChallengeId(),
                    participant.getActivityId(),
                    participant.getJoinedAt());
            try {
                challengeJoinedPublisher.publish(event);
                publicationMarker.markJoinedPublished(
                        event.tenantId(), event.challengeId(), event.userId(), event.joinedAt());
            } catch (RuntimeException exception) {
                LOGGER.warn(
                        "Failed to relay ChallengeJoined for challengeId={} tenantId={} userId={} joinedAt={}",
                        event.challengeId(),
                        event.tenantId(),
                        event.userId(),
                        event.joinedAt(),
                        exception);
            }
        }

        List<ChallengeParticipantEntity> unpublishedLeaves = participantRepository
                .findTop100ByLeftPublishedAtIsNullAndLeftAtBeforeOrderByLeftAtAsc(
                        Instant.now().minusSeconds(30));
        for (ChallengeParticipantEntity participant : unpublishedLeaves) {
            ChallengeLeft event = new ChallengeLeft(
                    participant.getTenantId(),
                    participant.getUserId(),
                    participant.getChallengeId(),
                    participant.getActivityId(),
                    participant.getLeftAt());
            try {
                challengeLeftPublisher.publish(event);
                publicationMarker.markLeftPublished(
                        event.tenantId(), event.challengeId(), event.userId(), event.leftAt());
            } catch (RuntimeException exception) {
                LOGGER.warn(
                        "Failed to relay ChallengeLeft for challengeId={} tenantId={} userId={} leftAt={}",
                        event.challengeId(),
                        event.tenantId(),
                        event.userId(),
                        event.leftAt(),
                        exception);
            }
        }
    }
}
