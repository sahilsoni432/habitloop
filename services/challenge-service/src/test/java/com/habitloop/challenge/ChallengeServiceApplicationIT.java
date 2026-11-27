package com.habitloop.challenge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.challenge.api.JwtTestConfiguration;
import com.habitloop.challenge.application.ActivityOwnershipVerifier;
import com.habitloop.challenge.application.ChallengeLeftPayload;
import com.habitloop.challenge.application.ChallengeJoinedRelay;
import com.habitloop.challenge.application.ChallengeJoinedPayload;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantEntity;
import com.habitloop.challenge.infrastructure.persistence.ChallengeParticipantRepository;
import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "HABITLOOP_JWT_SECRET=01234567890123456789012345678901")
@AutoConfigureMockMvc
@Import(JwtTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class ChallengeServiceApplicationIT {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private ChallengeParticipantRepository participantRepository;

    @Autowired
    private ChallengeJoinedRelay challengeJoinedRelay;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private ActivityOwnershipVerifier activityOwnershipVerifier;

    @MockBean
    private DomainEventPublisher domainEventPublisher;

    @Test
    void createsPrivateChallengeAutoJoinsCreatorAndPublishesDeterministicJoin() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        String token = token(userId, tenantId);

        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Read daily",
                                  "description": "Read for 20 minutes",
                                  "visibility": "PRIVATE",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value(userId.toString()))
                .andReturn();
        UUID challengeId = UUID.fromString(objectMapper.readTree(created.getResponse()
                        .getContentAsString())
                .path("id")
                .asText());

        mockMvc.perform(get("/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        ChallengeParticipantEntity membership = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(challengeId, userId, tenantId)
                .orElseThrow();
        assertThat(participantRepository.existsByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(
                challengeId, userId, tenantId)).isTrue();
        org.mockito.ArgumentCaptor<EventEnvelope> captor = org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher).publish(captor.capture());
        EventEnvelope event = captor.getValue();
        assertThat(event.type()).isEqualTo("ChallengeJoined");
        assertThat(event.tenantId()).isEqualTo(tenantId);
        assertThat(event.userId()).isEqualTo(userId.toString());
        assertThat(event.payload()).isEqualTo(new ChallengeJoinedPayload(challengeId, activityId));
        assertThat(event.eventId()).isEqualTo(UUID.nameUUIDFromBytes(
                (challengeId + ":" + userId + ":" + membership.getJoinedAt().toEpochMilli())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void publicJoinIsIdempotentAndPrivateChallengeIsHiddenFromAnotherTenant() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        String ownerToken = token(ownerId, tenantId);
        String userToken = token(userId, tenantId);
        String otherTenantToken = token(UUID.randomUUID(), UUID.randomUUID());

        MvcResult privateChallenge = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Private",
                                  "visibility": "PRIVATE",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        String privateId = objectMapper.readTree(privateChallenge.getResponse().getContentAsString())
                .path("id")
                .asText();
        mockMvc.perform(get("/api/challenges/{id}", privateId)
                        .header("Authorization", "Bearer " + otherTenantToken))
                .andExpect(status().isNotFound());

        MvcResult publicChallenge = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Public",
                                  "visibility": "PUBLIC",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        String publicId = objectMapper.readTree(publicChallenge.getResponse().getContentAsString())
                .path("id")
                .asText();
        String joinBody = """
                {"activityId":"%s"}
                """.formatted(activityId);

        mockMvc.perform(post("/api/challenges/{id}/join", publicId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(joinBody))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/challenges/{id}/join", publicId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(joinBody))
                .andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM challenge_participants WHERE challenge_id = ? AND user_id = ?",
                        Integer.class,
                        UUID.fromString(publicId),
                        userId))
                .isEqualTo(1);
        org.mockito.ArgumentCaptor<EventEnvelope> captor = org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher, org.mockito.Mockito.atLeastOnce()).publish(captor.capture());
        assertThat(captor.getAllValues().stream()
                        .filter(event -> userId.toString().equals(event.userId())
                                && new ChallengeJoinedPayload(UUID.fromString(publicId), activityId)
                                        .equals(event.payload()))
                        .count())
                .isEqualTo(1);
    }

    @Test
    void inviteCanJoinPrivateChallengeAndExpiresInSevenDays() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID invitedUserId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        String ownerToken = token(ownerId, tenantId);
        String invitedUserToken = token(invitedUserId, tenantId);
        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Private invitation",
                                  "visibility": "PRIVATE",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        String challengeId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("id")
                .asText();
        MvcResult invite = mockMvc.perform(post("/api/challenges/{id}/invites", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode inviteBody = objectMapper.readTree(invite.getResponse().getContentAsString());
        String code = inviteBody.path("code").asText();
        Instant expiresAt = Instant.parse(inviteBody.path("expiresAt").asText());
        assertThat(expiresAt).isAfter(Instant.now().plusSeconds(6 * 24 * 60 * 60));
        assertThat(expiresAt).isBefore(Instant.now().plusSeconds(8 * 24 * 60 * 60));

        mockMvc.perform(get("/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + invitedUserToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/challenges/invites/{code}/accept", code)
                        .header("Authorization", "Bearer " + invitedUserToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(activityId)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + invitedUserToken))
                .andExpect(status().isOk());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}/participants/me", challengeId)
                        .header("Authorization", "Bearer " + invitedUserToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + invitedUserToken))
                .andExpect(status().isNotFound());

        UUID alternateActivityId = UUID.randomUUID();
        mockMvc.perform(post("/api/challenges/invites/{code}/accept", code)
                        .header("Authorization", "Bearer " + invitedUserToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(alternateActivityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activityId").value(alternateActivityId.toString()));
        mockMvc.perform(get("/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + invitedUserToken))
                .andExpect(status().isOk());
    }

    @Test
    void leaveAndRejoinPublishDistinctMembershipEvents() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID firstActivityId = UUID.randomUUID();
        UUID secondActivityId = UUID.randomUUID();
        String token = token(userId, tenantId);
        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Membership lifecycle",
                                  "visibility": "PUBLIC",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(firstActivityId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID challengeId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("id")
                .asText());
        Instant firstJoinedAt = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(challengeId, userId, tenantId)
                .orElseThrow()
                .getJoinedAt();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}/participants/me", challengeId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        Instant leftAt = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNotNull(challengeId, userId, tenantId)
                .orElseThrow()
                .getLeftAt();
        mockMvc.perform(post("/api/challenges/{id}/join", challengeId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(secondActivityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activityId").value(secondActivityId.toString()));
        Instant secondJoinedAt = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(challengeId, userId, tenantId)
                .orElseThrow()
                .getJoinedAt();

        org.mockito.ArgumentCaptor<EventEnvelope> captor = org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher, org.mockito.Mockito.times(3)).publish(captor.capture());
        List<EventEnvelope> events = captor.getAllValues();
        assertThat(events.stream().filter(event -> event.type().equals("ChallengeJoined")))
                .hasSize(2)
                .extracting(EventEnvelope::eventId)
                .doesNotHaveDuplicates();
        assertThat(events.stream().filter(event -> event.type().equals("ChallengeLeft")))
                .hasSize(1);
        assertThat(events.stream()
                        .filter(event -> event.type().equals("ChallengeJoined"))
                        .map(EventEnvelope::eventId))
                .containsExactlyInAnyOrder(
                        UUID.nameUUIDFromBytes((challengeId + ":" + userId + ":" + firstJoinedAt.toEpochMilli())
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                        UUID.nameUUIDFromBytes((challengeId + ":" + userId + ":" + secondJoinedAt.toEpochMilli())
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        EventEnvelope leaveEvent = events.stream()
                .filter(event -> event.type().equals("ChallengeLeft"))
                .findFirst()
                .orElseThrow();
        assertThat(leaveEvent.payload()).isEqualTo(new ChallengeLeftPayload(challengeId, firstActivityId));
        assertThat(leaveEvent.eventId()).isEqualTo(UUID.nameUUIDFromBytes(
                (challengeId + ":" + userId + ":left:" + leftAt.toEpochMilli())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(participantRepository
                        .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(challengeId, userId, tenantId))
                .get()
                .extracting(ChallengeParticipantEntity::getActivityId)
                .isEqualTo(secondActivityId);
    }

    @Test
    void ownerCanDeleteChallengeAndAllActiveParticipantsLeave() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        String ownerToken = token(ownerId, tenantId);
        String participantToken = token(participantId, tenantId);
        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Owner deletion",
                                  "visibility": "PUBLIC",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID challengeId = UUID.fromString(objectMapper.readTree(created.getResponse()
                        .getContentAsString())
                .path("id")
                .asText());
        String inviteCode = objectMapper.readTree(mockMvc.perform(post(
                                "/api/challenges/{id}/invites", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString())
                .path("code")
                .asText();

        mockMvc.perform(post("/api/challenges/{id}/join", challengeId)
                        .header("Authorization", "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isOk());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + participantToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/challenges/{id}", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
        JsonNode challenges = objectMapper.readTree(mockMvc.perform(get("/api/challenges")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(challenges.findValuesAsText("id")).doesNotContain(challengeId.toString());
        mockMvc.perform(get("/api/challenges/{id}/participants", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/challenges/{id}/join", challengeId)
                        .header("Authorization", "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/challenges/{id}/invites", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/challenges/invites/{code}/accept", inviteCode)
                        .header("Authorization", "Bearer " + participantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isNotFound());

        for (UUID userId : List.of(ownerId, participantId)) {
            ChallengeParticipantEntity leftParticipant = participantRepository
                    .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNotNull(challengeId, userId, tenantId)
                    .orElseThrow();
            assertThat(leftParticipant.getLeftAt()).isNotNull();
        }
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT deleted_at FROM challenges WHERE id = ?",
                        java.sql.Timestamp.class,
                        challengeId))
                .isNotNull();
    }

    @Test
    void expiredInviteReturnsGone() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        String ownerToken = token(ownerId, tenantId);
        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Expired invite",
                                  "visibility": "PRIVATE",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        String challengeId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("id")
                .asText();
        JsonNode invite = objectMapper.readTree(mockMvc.perform(post("/api/challenges/{id}/invites", challengeId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String code = invite.path("code").asText();
        jdbcTemplate.update(
                "UPDATE challenge_invites SET expires_at = ? WHERE code = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)),
                code);

        mockMvc.perform(post("/api/challenges/invites/{code}/accept", code)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"activityId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.detail").value("Invite expired."));
    }

    @Test
    void failedPublicationRemainsPendingAndRelayRetriesWithStableEventId() throws Exception {
        doThrow(new IllegalStateException("publisher unavailable"))
                .when(domainEventPublisher)
                .publish(any(EventEnvelope.class));
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + token(userId, tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Relay retry",
                                  "visibility": "PUBLIC",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID challengeId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("id")
                .asText());
        ChallengeParticipantEntity pending = participantRepository
                .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(challengeId, userId, tenantId)
                .orElseThrow();
        assertThat(pending.getPublishedAt()).isNull();
        Instant pendingJoinedAt = Instant.now().minusSeconds(60);
        jdbcTemplate.update(
                "UPDATE challenge_participants SET joined_at = ? WHERE challenge_id = ? AND user_id = ?",
                java.sql.Timestamp.from(pendingJoinedAt),
                challengeId,
                userId);

        reset(domainEventPublisher);
        challengeJoinedRelay.relayUnpublishedJoins();

        org.mockito.ArgumentCaptor<EventEnvelope> captor = org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher).publish(captor.capture());
        assertThat(captor.getValue().eventId()).isEqualTo(UUID.nameUUIDFromBytes(
                (challengeId + ":" + userId + ":" + pendingJoinedAt.toEpochMilli())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(participantRepository
                        .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNull(challengeId, userId, tenantId))
                .get()
                .extracting(ChallengeParticipantEntity::getPublishedAt)
                .isNotNull();
    }

    @Test
    void failedLeavePublicationIsRetriedByRelay() throws Exception {
        doThrow(new IllegalStateException("publisher unavailable"))
                .when(domainEventPublisher)
                .publish(any(EventEnvelope.class));
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        MvcResult created = mockMvc.perform(post("/api/challenges")
                        .header("Authorization", "Bearer " + token(userId, tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Leave relay retry",
                                  "visibility": "PUBLIC",
                                  "startDate": "2026-11-25",
                                  "endDate": "2026-12-01",
                                  "activityId": "%s"
                                }
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID challengeId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("id")
                .asText());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/challenges/{id}/participants/me", challengeId)
                        .header("Authorization", "Bearer " + token(userId, tenantId)))
                .andExpect(status().isNoContent());
        Instant relayJoinedAt = Instant.now().minusSeconds(60);
        Instant relayLeftAt = relayJoinedAt.plusMillis(1);
        jdbcTemplate.update(
                """
                UPDATE challenge_participants
                SET joined_at = ?, left_at = ?
                WHERE challenge_id = ? AND user_id = ?
                """,
                java.sql.Timestamp.from(relayJoinedAt),
                java.sql.Timestamp.from(relayLeftAt),
                challengeId,
                userId);

        reset(domainEventPublisher);
        challengeJoinedRelay.relayUnpublishedJoins();

        org.mockito.ArgumentCaptor<EventEnvelope> captor = org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher, org.mockito.Mockito.times(2)).publish(captor.capture());
        assertThat(captor.getAllValues()).extracting(EventEnvelope::type)
                .containsExactly("ChallengeJoined", "ChallengeLeft");
        assertThat(captor.getAllValues().get(1).eventId()).isEqualTo(UUID.nameUUIDFromBytes(
                (challengeId + ":" + userId + ":left:" + relayLeftAt.toEpochMilli())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(participantRepository
                        .findByIdChallengeIdAndIdUserIdAndTenantIdAndLeftAtIsNotNull(
                                challengeId, userId, tenantId))
                .get()
                .extracting(ChallengeParticipantEntity::getLeftPublishedAt)
                .isNotNull();
    }

    private String token(UUID userId, UUID tenantId) {
        Instant issuedAt = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .subject(userId.toString())
                        .issuedAt(issuedAt)
                        .expiresAt(issuedAt.plusSeconds(3600))
                        .claim("tenant_id", tenantId.toString())
                        .claim("roles", List.of("USER"))
                        .build())).getTokenValue();
    }
}
