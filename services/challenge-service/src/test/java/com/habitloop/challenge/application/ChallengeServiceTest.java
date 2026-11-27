package com.habitloop.challenge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.challenge.domain.ChallengeVisibility;
import com.habitloop.challenge.infrastructure.persistence.ChallengeEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeInviteRepository;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantRepository;
import com.habitloop.challenge.infrastructure.persistence.ChallengeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ChallengeServiceTest {

    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID CHALLENGE_ID = UUID.randomUUID();
    private static final UUID ACTIVITY_ID = UUID.randomUUID();

    @Mock
    private ChallengeRepository challengeRepository;

    @Mock
    private ChallengeParticipantRepository participantRepository;

    @Mock
    private ChallengeInviteRepository inviteRepository;

    @Mock
    private ActivityOwnershipVerifier activityOwnershipVerifier;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    private ChallengeService challengeService;
    private ChallengeEntity publicChallenge;

    @BeforeEach
    void setUp() {
        challengeService = new ChallengeService(
                challengeRepository,
                participantRepository,
                inviteRepository,
                activityOwnershipVerifier,
                applicationEventPublisher);
        publicChallenge = new ChallengeEntity(
                TENANT_ID,
                USER_ID,
                "Daily walk",
                null,
                ChallengeVisibility.PUBLIC,
                LocalDate.parse("2026-11-25"),
                LocalDate.parse("2026-12-01"));
    }

    @Test
    void firstJoinPersistsAndPublishesWhileRepeatedJoinIsNoOp() {
        when(challengeRepository.findByIdAndTenantIdAndDeletedAtIsNull(publicChallenge.getId(), TENANT_ID))
                .thenReturn(Optional.of(publicChallenge));
        when(participantRepository.startMembership(
                        any(), any(), any(), any(), any()))
                .thenReturn(1, 0);
        Instant joinedAt = Instant.now();
        when(participantRepository.findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
                        publicChallenge.getId(), USER_ID, TENANT_ID))
                .thenReturn(Optional.of(new ChallengeParticipantEntity(
                        TENANT_ID, publicChallenge.getId(), USER_ID, ACTIVITY_ID, joinedAt, null)));

        ChallengeParticipantResponse first = challengeService.joinPublic(
                TENANT_ID,
                USER_ID,
                publicChallenge.getId().toString(),
                new JoinChallengeRequest(ACTIVITY_ID.toString()),
                "jwt");
        ChallengeParticipantResponse second = challengeService.joinPublic(
                TENANT_ID,
                USER_ID,
                publicChallenge.getId().toString(),
                new JoinChallengeRequest(ACTIVITY_ID.toString()),
                "jwt");

        assertThat(first.userId()).isEqualTo(USER_ID);
        assertThat(second.activityId()).isEqualTo(ACTIVITY_ID);
        verify(activityOwnershipVerifier, org.mockito.Mockito.times(2)).verifyOwnership(ACTIVITY_ID.toString(), "jwt");
        org.mockito.ArgumentCaptor<ChallengeJoined> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(ChallengeJoined.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().joinedAt()).isEqualTo(joinedAt);
    }

    @Test
    void privateChallengeCannotBeJoinedThroughPublicJoinEndpoint() {
        ChallengeEntity privateChallenge = new ChallengeEntity(
                TENANT_ID,
                USER_ID,
                "Private challenge",
                null,
                ChallengeVisibility.PRIVATE,
                LocalDate.parse("2026-11-25"),
                LocalDate.parse("2026-12-01"));
        when(challengeRepository.findByIdAndTenantIdAndDeletedAtIsNull(privateChallenge.getId(), TENANT_ID))
                .thenReturn(Optional.of(privateChallenge));

        assertThatThrownBy(() -> challengeService.joinPublic(
                        TENANT_ID,
                        UUID.randomUUID(),
                        privateChallenge.getId().toString(),
                        new JoinChallengeRequest(ACTIVITY_ID.toString()),
                        "jwt"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        verify(activityOwnershipVerifier, never()).verifyOwnership(any(), any());
        verify(participantRepository, never()).startMembership(any(), any(), any(), any(), any());
    }

    @Test
    void invalidDateRangeIsRejectedBeforeActivityVerificationOrPersistence() {
        CreateChallengeRequest request = new CreateChallengeRequest(
                "Challenge",
                null,
                ChallengeVisibility.PUBLIC,
                LocalDate.parse("2026-12-02"),
                LocalDate.parse("2026-12-01"),
                ACTIVITY_ID.toString());

        assertThatThrownBy(() -> challengeService.create(TENANT_ID, USER_ID, request, "jwt"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
        verify(activityOwnershipVerifier, never()).verifyOwnership(any(), any());
        verify(challengeRepository, never()).saveAndFlush(any());
    }
}
