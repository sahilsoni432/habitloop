package com.habitloop.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.activity.api.JwtTestConfiguration;
import com.habitloop.activity.application.ActivityLoggedPayload;
import com.habitloop.activity.application.ActivityLoggedRelay;
import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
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
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import static org.awaitility.Awaitility.await;

@SpringBootTest(properties = "HABITLOOP_JWT_SECRET=01234567890123456789012345678901")
@AutoConfigureMockMvc
@Import(JwtTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class ActivityServiceApplicationIT {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    private static final LocalStackContainer LOCALSTACK = new LocalStackContainer(
                    DockerImageName.parse("localstack/localstack:3.8.1"))
            .withServices(LocalStackContainer.Service.SQS);

    private static String activityLogQueueUrl;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.cloud.aws.endpoint", () -> LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.SQS)
                .toString());
        registry.add("spring.cloud.aws.region.static", LOCALSTACK::getRegion);
        registry.add("spring.cloud.aws.credentials.access-key", LOCALSTACK::getAccessKey);
        registry.add("spring.cloud.aws.credentials.secret-key", LOCALSTACK::getSecretKey);
        registry.add("habitloop.queues.activity-log-requests", ActivityServiceApplicationIT::activityLogQueueUrl);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ActivityLoggedRelay activityLoggedRelay;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private DomainEventPublisher domainEventPublisher;

    @Test
    void createAndLogTwiceWithSameKeyStoresOneLogAndPublishesOneEvent() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        String token = token(userId, tenantId);
        MvcResult createResult = mockMvc.perform(post("/api/activities")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Walk",
                                  "frequency": "DAILY",
                                  "daysOfWeek": [],
                                  "preferredTime": "12:00:00",
                                  "timezone": "UTC"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String activityId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("id")
                .asText();
        String logBody = """
                {
                  "status": "DONE",
                  "loggedFor": "2026-11-25",
                  "source": "UI"
                }
                """;

        MvcResult firstLog = mockMvc.perform(post("/api/activities/{id}/logs", activityId)
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "integration-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logBody))
                .andExpect(status().isCreated())
                .andReturn();
        String firstLogId = objectMapper.readTree(firstLog.getResponse().getContentAsString())
                .path("id")
                .asText();

        mockMvc.perform(post("/api/activities/{id}/logs", activityId)
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "integration-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstLogId));

        MvcResult logsResult = mockMvc.perform(get("/api/activities/{id}/logs", activityId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode logs = objectMapper.readTree(logsResult.getResponse().getContentAsString());
        assertThat(logs).hasSize(1);

        org.mockito.ArgumentCaptor<EventEnvelope> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher, times(1)).publish(eventCaptor.capture());
        EventEnvelope event = eventCaptor.getValue();
        assertThat(event.type()).isEqualTo("ActivityLogged");
        assertThat(event.source()).isEqualTo("habitloop.activity");
        assertThat(event.tenantId()).isEqualTo(tenantId);
        assertThat(event.userId()).isEqualTo(userId.toString());
        assertThat(event.payload())
                .isEqualTo(new ActivityLoggedPayload(
                        UUID.fromString(activityId),
                        UUID.fromString(firstLogId),
                        ActivityLogStatus.DONE,
                        LocalDate.parse("2026-11-25"),
                        activityLogRepository.findByTenantIdAndIdempotencyKey(tenantId, "integration-key")
                                .orElseThrow()
                                .getOccurredAt(),
                        "UTC",
                        ActivityLogSource.UI));

        mockMvc.perform(delete("/api/activities/{id}", activityId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/activities/{id}", activityId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/activities/{id}/logs", activityId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void failedPublishKeepsPostSuccessfulAndRelayRetriesWithStableEventId() throws Exception {
        doThrow(new IllegalStateException("publisher unavailable"))
                .when(domainEventPublisher)
                .publish(any(EventEnvelope.class));

        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        String token = token(userId, tenantId);
        MvcResult createResult = mockMvc.perform(post("/api/activities")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Read",
                                  "frequency": "DAILY",
                                  "daysOfWeek": [],
                                  "preferredTime": "12:00:00",
                                  "timezone": "UTC"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String activityId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("id")
                .asText();
        String idempotencyKey = UUID.randomUUID().toString();

        MvcResult logResult = mockMvc.perform(post("/api/activities/{id}/logs", activityId)
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "DONE",
                                  "loggedFor": "2026-11-25",
                                  "source": "UI"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String logId = objectMapper.readTree(logResult.getResponse().getContentAsString())
                .path("id")
                .asText();
        assertThat(activityLogRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey))
                .get()
                .extracting(log -> log.getPublishedAt())
                .isNull();

        jdbcTemplate.update(
                "UPDATE activity_logs SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                UUID.fromString(logId));
        reset(domainEventPublisher);

        activityLoggedRelay.relayUnpublishedLogs();

        org.mockito.ArgumentCaptor<EventEnvelope> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().eventId()).isEqualTo(UUID.fromString(logId));
        assertThat(activityLogRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey))
                .get()
                .extracting(log -> log.getPublishedAt())
                .isNotNull();
    }

    @Test
    void duplicateActivityLogRequestedMessagesCreateOneDeviceLog() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        String token = token(userId, tenantId);
        MvcResult createResult = mockMvc.perform(post("/api/activities")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Cycle",
                                  "frequency": "DAILY",
                                  "daysOfWeek": [],
                                  "preferredTime": "08:00:00",
                                  "timezone": "Asia/Kolkata"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String activityId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("id")
                .asText();
        String idempotencyKey = "device:localstack-duplicate-1";
        String message = """
                {
                  "version": "0",
                  "id": "%s",
                  "detail-type": "ActivityLogRequested",
                  "source": "habitloop.event-normalizer",
                  "account": "000000000000",
                  "time": "2026-11-24T20:00:00Z",
                  "region": "us-east-1",
                  "resources": [],
                  "detail": {
                    "eventId": "%s",
                    "type": "ActivityLogRequested",
                    "version": 1,
                    "tenantId": "%s",
                    "userId": "%s",
                    "occurredAt": "2026-11-24T20:00:00Z",
                    "source": "habitloop.event-normalizer",
                    "payload": {
                      "activityId": "%s",
                      "status": "DONE",
                      "loggedFor": "2026-11-24",
                      "source": "DEVICE",
                      "idempotencyKey": "%s",
                      "provider": "FITBIT",
                      "eventType": "STEPS_GOAL_MET",
                      "value": 10000,
                      "valueUnit": "STEPS"
                    }
                  }
                }
                """
                .formatted(
                        UUID.randomUUID(),
                        UUID.nameUUIDFromBytes("ActivityLogRequested:localstack-duplicate-1"
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                        tenantId,
                        userId,
                        activityId,
                        idempotencyKey);

        try (SqsClient sqsClient = localSqsClient()) {
            sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(activityLogQueueUrl())
                    .messageBody(message)
                    .build());
            sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(activityLogQueueUrl())
                    .messageBody(message)
                    .build());

            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                var attributes = sqsClient.getQueueAttributes(GetQueueAttributesRequest.builder()
                                .queueUrl(activityLogQueueUrl())
                                .attributeNames(
                                        QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES,
                                        QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES_NOT_VISIBLE)
                                .build())
                        .attributes();
                assertThat(attributes.get(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES)).isEqualTo("0");
                assertThat(attributes.get(QueueAttributeName.APPROXIMATE_NUMBER_OF_MESSAGES_NOT_VISIBLE))
                        .isEqualTo("0");
            });
        }

        var storedLog = activityLogRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
        assertThat(storedLog).isPresent();
        assertThat(storedLog.get().getSource()).isEqualTo(ActivityLogSource.DEVICE);
        assertThat(storedLog.get().getActivityId()).isEqualTo(UUID.fromString(activityId));
        assertThat(storedLog.get().getLoggedFor()).isEqualTo(LocalDate.parse("2026-11-25"));
        assertThat(storedLog.get().getOccurredAt()).isEqualTo(Instant.parse("2026-11-24T20:00:00Z"));
        assertThat(storedLog.get().getTimezone()).isEqualTo("Asia/Kolkata");
        assertThat(activityLogRepository.findAllByTenantIdAndActivityIdAndUserIdOrderByLoggedForDescCreatedAtDesc(
                        tenantId, UUID.fromString(activityId), userId))
                .hasSize(1);
        org.mockito.ArgumentCaptor<EventEnvelope> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher, times(1)).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().payload())
                .isEqualTo(new ActivityLoggedPayload(
                        UUID.fromString(activityId),
                        storedLog.get().getId(),
                        ActivityLogStatus.DONE,
                        LocalDate.parse("2026-11-25"),
                        Instant.parse("2026-11-24T20:00:00Z"),
                        "Asia/Kolkata",
                        ActivityLogSource.DEVICE));
    }

    private static synchronized String activityLogQueueUrl() {
        if (activityLogQueueUrl == null) {
            try (SqsClient sqsClient = localSqsClient()) {
                activityLogQueueUrl = sqsClient.createQueue(CreateQueueRequest.builder()
                                .queueName("activity-log-requests")
                                .build())
                        .queueUrl();
            }
        }
        return activityLogQueueUrl;
    }

    private static SqsClient localSqsClient() {
        return SqsClient.builder()
                .endpointOverride(LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.SQS))
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
                .build();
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
