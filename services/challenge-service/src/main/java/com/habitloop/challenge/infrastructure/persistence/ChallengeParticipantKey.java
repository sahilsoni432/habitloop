package com.habitloop.challenge.infrastructure.persistence;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Embeddable;

@Embeddable
public class ChallengeParticipantKey implements Serializable {

    private UUID challengeId;
    private UUID userId;

    protected ChallengeParticipantKey() {
    }

    public ChallengeParticipantKey(UUID challengeId, UUID userId) {
        this.challengeId = challengeId;
        this.userId = userId;
    }

    public UUID getChallengeId() {
        return challengeId;
    }

    public UUID getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ChallengeParticipantKey that)) {
            return false;
        }
        return Objects.equals(challengeId, that.challengeId) && Objects.equals(userId, that.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(challengeId, userId);
    }
}
