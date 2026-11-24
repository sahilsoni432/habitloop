package com.habitloop.challenge.application;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChallengePublicationMarker {

    private final ChallengeParticipantRepository participantRepository;

    public ChallengePublicationMarker(ChallengeParticipantRepository participantRepository) {
        this.participantRepository = participantRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markJoinedPublished(UUID tenantId, UUID challengeId, UUID userId, Instant joinedAt) {
        participantRepository.markJoinedPublished(
                tenantId, challengeId, userId, joinedAt, Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markLeftPublished(UUID tenantId, UUID challengeId, UUID userId, Instant leftAt) {
        participantRepository.markLeftPublished(tenantId, challengeId, userId, leftAt, Instant.now());
    }
}
