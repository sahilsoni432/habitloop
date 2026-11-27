package com.habitloop.challenge.application;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.habitloop.challenge.domain.ChallengeVisibility;
import com.habitloop.challenge.infrastructure.persistence.ChallengeEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeInviteEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeInviteRepository;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantRepository;
import com.habitloop.challenge.infrastructure.persistence.ChallengeRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChallengeService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long INVITE_LIFETIME_DAYS = 7;

    private final ChallengeRepository challengeRepository;
    private final ChallengeParticipantRepository participantRepository;
    private final ChallengeInviteRepository inviteRepository;
    private final ActivityOwnershipVerifier activityOwnershipVerifier;
    private final ApplicationEventPublisher applicationEventPublisher;

    public ChallengeService(
            ChallengeRepository challengeRepository,
            ChallengeParticipantRepository participantRepository,
            ChallengeInviteRepository inviteRepository,
            ActivityOwnershipVerifier activityOwnershipVerifier,
            ApplicationEventPublisher applicationEventPublisher) {
        this.challengeRepository = challengeRepository;
        this.participantRepository = participantRepository;
        this.inviteRepository = inviteRepository;
        this.activityOwnershipVerifier = activityOwnershipVerifier;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Transactional
    public ChallengeResponse create(
            UUID tenantId, UUID userId, CreateChallengeRequest request, String accessToken) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "endDate must be on or after startDate.");
        }
        UUID activityId = verifyActivity(request.activityId(), accessToken);
        ChallengeEntity challenge = challengeRepository.saveAndFlush(new ChallengeEntity(
                tenantId,
                userId,
                request.name().trim(),
                normalizeDescription(request.description()),
                request.visibility(),
                request.startDate(),
                request.endDate()));
        join(challenge, tenantId, userId, activityId);
        return toResponse(challenge);
    }

    @Transactional(readOnly = true)
    public List<ChallengeResponse> list(UUID tenantId, UUID userId) {
        return challengeRepository
                .findVisibleToUser(tenantId, userId, ChallengeVisibility.PUBLIC)
                .stream()
                .map(ChallengeService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ChallengeResponse get(UUID tenantId, UUID userId, String challengeId) {
        return toResponse(findVisibleChallenge(tenantId, userId, challengeId));
    }

    @Transactional
    public ChallengeParticipantResponse joinPublic(
            UUID tenantId, UUID userId, String challengeId, JoinChallengeRequest request, String accessToken) {
        ChallengeEntity challenge = findChallenge(tenantId, challengeId);
        if (challenge.getVisibility() != ChallengeVisibility.PUBLIC) {
            throw notFound();
        }
        UUID activityId = verifyActivity(request.activityId(), accessToken);
        return join(challenge, tenantId, userId, activityId);
    }

    @Transactional
    public ChallengeInviteResponse createInvite(
            UUID tenantId, UUID userId, String challengeId) {
        ChallengeEntity challenge = findVisibleChallenge(tenantId, userId, challengeId);
        if (!participantRepository.existsByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
                challenge.getId(), userId, tenantId)) {
            throw notFound();
        }
        Instant expiresAt = Instant.now().plus(INVITE_LIFETIME_DAYS, ChronoUnit.DAYS);
        String code = newInviteCode();
        inviteRepository.saveAndFlush(new ChallengeInviteEntity(
                tenantId, challenge.getId(), code, userId, expiresAt));
        return new ChallengeInviteResponse(code, expiresAt);
    }

    @Transactional
    public ChallengeParticipantResponse acceptInvite(
            UUID tenantId, UUID userId, String code, JoinChallengeRequest request, String accessToken) {
        ChallengeInviteEntity invite =
                inviteRepository.findByTenantIdAndCode(tenantId, code).orElseThrow(ChallengeService::notFound);
        ChallengeEntity challenge = challengeRepository
                .findByIdAndTenantIdAndDeletedAtIsNull(invite.getChallengeId(), tenantId)
                .orElseThrow(ChallengeService::notFound);
        if (!invite.getExpiresAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Invite expired.");
        }
        UUID activityId = verifyActivity(request.activityId(), accessToken);
        return join(challenge, tenantId, userId, activityId);
    }

    @Transactional(readOnly = true)
    public List<ChallengeParticipantResponse> participants(
            UUID tenantId, UUID userId, String challengeId) {
        ChallengeEntity challenge = findVisibleChallenge(tenantId, userId, challengeId);
        return participantRepository
                .findAllByTenantIdAndIdChallengeIdAndLeftAtIsNullOrderByJoinedAtAsc(
                        tenantId, challenge.getId())
                .stream()
                .map(ChallengeService::toParticipantResponse)
                .toList();
    }

    @Transactional
    public void leave(UUID tenantId, UUID userId, String challengeId) {
        ChallengeEntity challenge = findVisibleChallenge(tenantId, userId, challengeId);
        Instant leftAt = Instant.now();
        int ended = participantRepository.endMembership(challenge.getId(), userId, tenantId, leftAt);
        if (ended == 0) {
            throw notFound();
        }
        ChallengeParticipantEntity participant = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNotNull(
                        challenge.getId(), userId, tenantId)
                .orElseThrow(() -> new IllegalStateException("Challenge membership disappeared after leave."));
        applicationEventPublisher.publishEvent(new ChallengeLeft(
                tenantId,
                userId,
                challenge.getId(),
                participant.getActivityId(),
                participant.getLeftAt()));
    }

    @Transactional
    public void delete(UUID tenantId, UUID userId, String challengeId) {
        ChallengeEntity challenge = findChallenge(tenantId, challengeId);
        if (!challenge.getOwnerId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the challenge owner can delete it.");
        }
        Instant deletedAt = Instant.now();
        challenge.markDeleted(deletedAt);
        participantRepository.endAllMemberships(challenge.getId(), tenantId, deletedAt);
    }

    private ChallengeParticipantResponse join(
            ChallengeEntity challenge, UUID tenantId, UUID userId, UUID activityId) {
        Instant joinedAt = Instant.now();
        int started = participantRepository.startMembership(
                tenantId, challenge.getId(), userId, activityId, joinedAt);
        ChallengeParticipantEntity participant = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
                        challenge.getId(), userId, tenantId)
                .orElseThrow(() -> new IllegalStateException("Challenge participant was not persisted."));
        if (started == 1) {
            applicationEventPublisher.publishEvent(new ChallengeJoined(
                    tenantId, userId, challenge.getId(), participant.getActivityId(), participant.getJoinedAt()));
        }
        return toParticipantResponse(participant);
    }

    private UUID verifyActivity(String activityId, String accessToken) {
        UUID id;
        try {
            id = UUID.fromString(activityId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown activity");
        }
        activityOwnershipVerifier.verifyOwnership(id.toString(), accessToken);
        return id;
    }

    private ChallengeEntity findVisibleChallenge(UUID tenantId, UUID userId, String challengeId) {
        ChallengeEntity challenge = findChallenge(tenantId, challengeId);
        if (challenge.getVisibility() == ChallengeVisibility.PRIVATE
                && !participantRepository.existsByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
                        challenge.getId(), userId, tenantId)) {
            throw notFound();
        }
        return challenge;
    }

    private ChallengeEntity findChallenge(UUID tenantId, String challengeId) {
        UUID id;
        try {
            id = UUID.fromString(challengeId);
        } catch (IllegalArgumentException exception) {
            throw notFound();
        }
        return challengeRepository
                .findByIdAndTenantIdAndDeletedAtIsNull(id, tenantId)
                .orElseThrow(ChallengeService::notFound);
    }

    private static String newInviteCode() {
        byte[] value = new byte[24];
        SECURE_RANDOM.nextBytes(value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Challenge not found.");
    }

    private static ChallengeResponse toResponse(ChallengeEntity challenge) {
        return new ChallengeResponse(
                challenge.getId(),
                challenge.getTenantId(),
                challenge.getOwnerId(),
                challenge.getName(),
                challenge.getDescription(),
                challenge.getVisibility(),
                challenge.getStartDate(),
                challenge.getEndDate(),
                challenge.getCreatedAt());
    }

    private static ChallengeParticipantResponse toParticipantResponse(ChallengeParticipantEntity participant) {
        return new ChallengeParticipantResponse(
                participant.getUserId(), participant.getActivityId(), participant.getJoinedAt());
    }
}
