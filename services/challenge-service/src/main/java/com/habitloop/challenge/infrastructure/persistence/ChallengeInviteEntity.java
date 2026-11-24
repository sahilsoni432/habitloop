package com.habitloop.challenge.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "challenge_invites")
public class ChallengeInviteEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "challenge_id", nullable = false)
    private UUID challengeId;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected ChallengeInviteEntity() {
    }

    public ChallengeInviteEntity(
            UUID tenantId, UUID challengeId, String code, UUID createdBy, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.challengeId = challengeId;
        this.code = code;
        this.createdBy = createdBy;
        this.expiresAt = expiresAt;
    }

    public UUID getChallengeId() {
        return challengeId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
