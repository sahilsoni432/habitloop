package com.habitloop.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import com.habitloop.integration.api.JwtTestConfiguration;
import com.habitloop.integration.application.ActivityOwnershipVerifier;
import com.habitloop.integration.application.DeviceEventReceivedPayload;
import com.habitloop.integration.application.RawDeviceEventRelay;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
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
class IntegrationServiceApplicationIT {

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
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RawDeviceEventRelay rawDeviceEventRelay;

    @MockBean
    private ActivityOwnershipVerifier activityOwnershipVerifier;

    @MockBean
    private DomainEventPublisher domainEventPublisher;

    @BeforeEach
    void clearDatabase() {
        jdbcTemplate.execute("TRUNCATE TABLE raw_device_events, integration_connections CASCADE");
        org.mockito.Mockito.reset(domainEventPublisher, activityOwnershipVerifier);
    }

    @Test
    void createsConnectionAndIngestsThenDeduplicatesAndPublishesWithRawEventId() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        String jwt = token(userId, tenantId);
        MvcResult createdConnection = mockMvc.perform(post("/api/integrations/connections")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider":"FITBIT","activityId":"%s"}
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.connection.provider").value("FITBIT"))
                .andReturn();

        JsonNode connectionBody =
                objectMapper.readTree(createdConnection.getResponse().getContentAsString());
        UUID connectionId = UUID.fromString(connectionBody.path("connection").path("id").asText());
        String ingestKey = connectionBody.path("ingestKey").asText();
        assertThat(java.util.Base64.getUrlDecoder().decode(ingestKey)).hasSize(32);
        mockMvc.perform(get("/api/integrations/connections")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(connectionId.toString()))
                .andExpect(jsonPath("$[0].ingestKey").doesNotExist());
        byte[] storedHash = jdbcTemplate.queryForObject(
                "SELECT ingest_key_hash FROM integration_connections WHERE id = ?",
                byte[].class,
                connectionId);
        assertThat(storedHash).hasSize(32).isNotEqualTo(ingestKey.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        String eventBody = """
                {"externalEventId":"fitbit-event-17","eventType":"STEPS_GOAL_MET","occurredAt":"%s","value":10000}
                """.formatted(Instant.now());
        MvcResult first = mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", ingestKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.value").value(10000))
                .andExpect(jsonPath("$.valueUnit").value("STEPS"))
                .andReturn();

        MvcResult replay = mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", ingestKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isOk())
                .andReturn();
        UUID rawEventId = UUID.fromString(objectMapper.readTree(first.getResponse().getContentAsString())
                .path("id")
                .asText());
        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString()).path("id").asText())
                .isEqualTo(rawEventId.toString());

        ArgumentCaptor<EventEnvelope> envelopeCaptor = ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher).publish(envelopeCaptor.capture());
        EventEnvelope envelope = envelopeCaptor.getValue();
        assertThat(envelope.eventId()).isEqualTo(rawEventId);
        assertThat(envelope.type()).isEqualTo("DeviceEventReceived");
        assertThat(envelope.tenantId()).isEqualTo(tenantId);
        assertThat(envelope.userId()).isEqualTo(userId.toString());
        assertThat(envelope.payload())
                .isEqualTo(new DeviceEventReceivedPayload(
                        connectionId,
                        activityId,
                        com.habitloop.integration.domain.IntegrationProvider.FITBIT,
                        "fitbit-event-17",
                        com.habitloop.integration.domain.DeviceEventType.STEPS_GOAL_MET,
                        Instant.parse(objectMapper.readTree(first.getResponse().getContentAsString())
                                .path("occurredAt")
                                .asText()),
                        10000,
                        com.habitloop.integration.domain.DeviceEventValueUnit.STEPS));
    }

    @Test
    void validatesEventRangesAndTenantScopesConnectionManagement() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        ConnectionCredentials credentials = createConnection(userId, tenantId);
        UUID connectionId = credentials.id();
        String key = credentials.key();
        String invalidValue = """
                {"externalEventId":"too-long-workout","eventType":"WORKOUT_COMPLETED","occurredAt":"%s","value":601}
                """.formatted(Instant.now());

        mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidValue))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("value must be 1–600 minutes for WORKOUT_COMPLETED."));
        mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalEventId":"overflow","eventType":"WORKOUT_COMPLETED","occurredAt":"%s","value":2147483648}
                                """.formatted(Instant.now())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("value must be 1–600 minutes for WORKOUT_COMPLETED."));
        mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalEventId":"missing-value","eventType":"SLEEP_GOAL_MET","occurredAt":"%s"}
                                """.formatted(Instant.now())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("value must be 60–1080 minutes for SLEEP_GOAL_MET."));
        mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validEvent().replace("\"value\":30", "\"value\":30,\"source\":\"spoofed\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unsupported event field: source."));
        mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(" ".repeat(8193)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Event body must be no larger than 8 KB."));

        mockMvc.perform(get("/api/integrations/connections")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(delete("/api/integrations/connections/{id}", connectionId)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/integrations/connections/{id}", connectionId)
                        .header("Authorization", "Bearer " + token(userId, tenantId)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/integrations/events/{id}", connectionId)
                        .header("X-Ingest-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validEvent()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingOrInvalidIngestKeyAndRequiresJwtForUserEndpoints() throws Exception {
        mockMvc.perform(get("/api/integrations/connections")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/integrations/events/{id}", UUID.randomUUID())
                        .header("X-Ingest-Key", "not-a-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validEvent()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsValidValueBoundariesAndDerivesUnitsFromEventType() throws Exception {
        ConnectionCredentials credentials = createConnection(UUID.randomUUID(), UUID.randomUUID());
        Object[][] cases = {
            {"WORKOUT_COMPLETED", 1, "MINUTES"},
            {"WORKOUT_COMPLETED", 600, "MINUTES"},
            {"STEPS_GOAL_MET", 1, "STEPS"},
            {"STEPS_GOAL_MET", 100000, "STEPS"},
            {"SLEEP_GOAL_MET", 60, "MINUTES"},
            {"SLEEP_GOAL_MET", 1080, "MINUTES"}
        };
        for (int index = 0; index < cases.length; index++) {
            String body = """
                    {"externalEventId":"boundary-%d","eventType":"%s","occurredAt":"%s","value":%d}
                    """.formatted(index, cases[index][0], Instant.now(), cases[index][1]);
            mockMvc.perform(post("/api/integrations/events/{id}", credentials.id())
                            .header("X-Ingest-Key", credentials.key())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.valueUnit").value(cases[index][2]));
        }
    }

    @Test
    void createsDemoEventsThroughTheSamePersistAndPublishPath() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        ConnectionCredentials credentials = createConnection(userId, tenantId);
        mockMvc.perform(post("/api/integrations/connections/{id}/demo-event", credentials.id())
                        .header("Authorization", "Bearer " + token(userId, tenantId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("WORKOUT_COMPLETED"))
                .andExpect(jsonPath("$.value").value(30))
                .andExpect(jsonPath("$.valueUnit").value("MINUTES"));

        ArgumentCaptor<EventEnvelope> captor = ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher).publish(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo("DeviceEventReceived");
        assertThat(captor.getValue().tenantId()).isEqualTo(tenantId);
    }

    @Test
    void retriesAnUnpublishedEventWithoutFailingTheIngestionResponse() throws Exception {
        ConnectionCredentials credentials = createConnection(UUID.randomUUID(), UUID.randomUUID());
        doThrow(new IllegalStateException("temporary publisher failure"))
                .doNothing()
                .when(domainEventPublisher)
                .publish(any(EventEnvelope.class));
        String body = validEvent();
        MvcResult result = mockMvc.perform(post("/api/integrations/events/{id}", credentials.id())
                        .header("X-Ingest-Key", credentials.key())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        UUID eventId = UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString())
                .path("id")
                .asText());
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT published_at FROM raw_device_events WHERE id = ?",
                        java.sql.Timestamp.class,
                        eventId))
                .isNull();

        jdbcTemplate.update(
                "UPDATE raw_device_events SET received_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' WHERE id = ?",
                eventId);
        rawDeviceEventRelay.relayUnpublishedEvents();

        verify(domainEventPublisher, times(2)).publish(any(EventEnvelope.class));
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT published_at FROM raw_device_events WHERE id = ?",
                        java.sql.Timestamp.class,
                        eventId))
                .isNotNull();
        doNothing().when(domainEventPublisher).publish(any(EventEnvelope.class));
    }

    private ConnectionCredentials createConnection(UUID userId, UUID tenantId) throws Exception {
        UUID activityId = UUID.randomUUID();
        MvcResult result = mockMvc.perform(post("/api/integrations/connections")
                        .header("Authorization", "Bearer " + token(userId, tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider":"DEMO_WEARABLE","activityId":"%s"}
                                """.formatted(activityId)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new ConnectionCredentials(
                UUID.fromString(body.path("connection").path("id").asText()),
                body.path("ingestKey").asText());
    }

    private record ConnectionCredentials(UUID id, String key) {
    }

    private static String validEvent() {
        return """
                {"externalEventId":"valid-event","eventType":"WORKOUT_COMPLETED","occurredAt":"%s","value":30}
                """.formatted(Instant.now());
    }

    private String token(UUID userId, UUID tenantId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("habitloop-test")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("tenant_id", tenantId.toString())
                .claim("roles", java.util.List.of("USER"))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

}
