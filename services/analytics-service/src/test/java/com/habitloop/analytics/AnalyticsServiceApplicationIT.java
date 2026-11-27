package com.habitloop.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@SpringBootTest(properties = "HABITLOOP_JWT_SECRET=01234567890123456789012345678901")
@AutoConfigureMockMvc
@Import(AnalyticsJwtTestConfiguration.class)
@Testcontainers
class AnalyticsServiceApplicationIT {

    private static final String TABLE = "habitloop-analytics-it";
    private static final String QUEUE = "analytics-events-it";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Container
    private static final LocalStackContainer LOCALSTACK = new LocalStackContainer(
                    DockerImageName.parse("localstack/localstack:3.8.1"))
            .withServices(LocalStackContainer.Service.SQS, LocalStackContainer.Service.DYNAMODB);

    private static String queueUrl;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @DynamicPropertySource
    static void awsProperties(DynamicPropertyRegistry registry) {
        LOCALSTACK.start();
        createResources();
        registry.add("spring.cloud.aws.endpoint", () -> LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.SQS)
                .toString());
        registry.add("spring.cloud.aws.region.static", LOCALSTACK::getRegion);
        registry.add("spring.cloud.aws.credentials.access-key", LOCALSTACK::getAccessKey);
        registry.add("spring.cloud.aws.credentials.secret-key", LOCALSTACK::getSecretKey);
        registry.add("habitloop.analytics.table", () -> TABLE);
        registry.add("habitloop.queues.analytics-events", () -> QUEUE);
    }

    @Test
    void duplicateActivityLoggedEventIsAppliedExactlyOnce() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        String timestamp = "2026-11-25T10:15:00Z";
        String message = eventMessage("ActivityLogged", eventId, tenantId, userId, timestamp, Map.of(
                "activityId", activityId,
                "status", "DONE",
                "loggedFor", "2026-11-25",
                "occurredAt", timestamp,
                "timezone", "UTC"));

        send(message);
        send(message);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            Map<String, AttributeValue> activity = item(
                    "TENANT#" + tenantId + "#USER#" + userId, "ACTIVITY#" + activityId);
            assertThat(activity).containsKey("doneDates");
            assertThat(activity.get("doneDates").ss()).containsExactly("2026-11-25");
            assertThat(activity).containsKey("hourCounts");
            assertThat(activity.get("hourCounts").m().get("10").n()).isEqualTo("1");
            Map<String, AttributeValue> user = item("TENANT#" + tenantId + "#USERS", "USER#" + userId);
            assertThat(user).containsKey("firstSeenDate");
            assertThat(user.get("firstSeenDate").s()).isEqualTo("2026-11-25");
            Map<String, AttributeValue> marker = item("EVENT#" + eventId, "MARKER");
            long expiresAt = Long.parseLong(marker.get("expiresAt").n());
            assertThat(expiresAt).isBetween(
                    Instant.now().getEpochSecond() + 29L * 24 * 60 * 60,
                    Instant.now().getEpochSecond() + 30L * 24 * 60 * 60 + 5);
        });
    }

    @Test
    void staleChallengeLeaveDoesNotOverrideNewerJoin() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID challengeId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        Instant joinAt = Instant.parse("2026-11-25T10:00:00Z");
        send(eventMessage("ChallengeJoined", UUID.randomUUID(), tenantId, userId, joinAt.toString(), Map.of(
                "challengeId", challengeId, "activityId", activityId)));
        send(eventMessage(
                "ChallengeLeft",
                UUID.randomUUID(),
                tenantId,
                userId,
                "2026-11-25T09:00:00Z",
                Map.of("challengeId", challengeId, "activityId", activityId)));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            Map<String, AttributeValue> member =
                    item("TENANT#" + tenantId + "#CHALLENGE#" + challengeId, "MEMBER#" + userId);
            assertThat(member).containsKey("joinedAt");
            assertThat(member.get("joinedAt").s()).isEqualTo(joinAt.toString());
            assertThat(member).doesNotContainKey("leftAt");
            assertThat(member.get("lastChangeAt").s()).isEqualTo(joinAt.toString());
        });
    }

    @Test
    void summaryCountsSeparateMissedAndDoneDays() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID missedEvent = activityEvent(
                tenantId, userId, activityId, "MISSED", "2026-11-24", "2026-11-24T10:00:00Z", "UTC");
        awaitProcessed(missedEvent);
        UUID doneEvent = activityEvent(
                tenantId, userId, activityId, "DONE", "2026-11-25", "2026-11-25T10:00:00Z", "UTC");
        awaitProcessed(doneEvent);

        mockMvc.perform(get("/api/analytics/summary").header("Authorization", bearer(userId, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].done").value(1))
                .andExpect(jsonPath("$[0].missed").value(1))
                .andExpect(jsonPath("$[0].completionRate").value(0.5));
    }

    @Test
    void doneWinsOverMissedForTheSameDay() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID missedEvent = activityEvent(
                tenantId, userId, activityId, "MISSED", "2026-11-25", "2026-11-25T09:00:00Z", "UTC");
        awaitProcessed(missedEvent);
        UUID doneEvent = activityEvent(
                tenantId, userId, activityId, "DONE", "2026-11-25", "2026-11-25T10:00:00Z", "UTC");
        awaitProcessed(doneEvent);

        mockMvc.perform(get("/api/analytics/summary").header("Authorization", bearer(userId, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].done").value(1))
                .andExpect(jsonPath("$[0].missed").value(0));
    }

    @Test
    void timingUsesOccurredAtHourInTheActivityTimezone() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID eventId = activityEvent(
                tenantId, userId, activityId, "DONE", "2026-11-25", "2026-11-25T10:15:00Z", "Asia/Kolkata");
        awaitProcessed(eventId);

        mockMvc.perform(get("/api/analytics/activities/{id}/timing", activityId)
                        .header("Authorization", bearer(userId, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.hourCounts.15").value(1));
    }

    @Test
    void challengeProgressRequiresAnActiveMembership() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID challengeId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID activeUser = UUID.randomUUID();
        UUID leftUser = UUID.randomUUID();
        Instant joinedAt = Instant.now().minusSeconds(30);
        UUID activeJoin = challengeEvent(
                "ChallengeJoined", tenantId, activeUser, challengeId, activityId, joinedAt);
        awaitProcessed(activeJoin);
        UUID leftJoin = challengeEvent(
                "ChallengeJoined", tenantId, leftUser, challengeId, activityId, joinedAt);
        awaitProcessed(leftJoin);
        UUID leave = challengeEvent(
                "ChallengeLeft", tenantId, leftUser, challengeId, activityId, Instant.now().minusSeconds(10));
        awaitProcessed(leave);

        mockMvc.perform(get("/api/analytics/challenges/{id}/progress", challengeId)
                        .header("Authorization", bearer(activeUser, tenantId)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/challenges/{id}/progress", challengeId)
                        .header("Authorization", bearer(UUID.randomUUID(), tenantId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/analytics/challenges/{id}/progress", challengeId)
                        .header("Authorization", bearer(leftUser, tenantId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void trendsRejectMoreThanNinetyDaysAndAnalyticsRequiresAuthentication() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        mockMvc.perform(get("/api/analytics/trends")
                        .param("days", "91")
                        .header("Authorization", bearer(userId, tenantId)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/analytics/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void trendsUseTheMostRecentlyUpdatedActivityTimezone() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ZoneId timezone = ZoneId.of("Etc/GMT+12");
        if (LocalDate.now(timezone).equals(LocalDate.now(ZoneId.of("UTC")))) {
            timezone = ZoneId.of("Pacific/Kiritimati");
        }
        LocalDate firstTrendDate = LocalDate.now(timezone).minusDays(89);
        Instant updatedAt = Instant.now();
        putTrendActivity(tenantId, userId, UUID.randomUUID(), "UTC", updatedAt.minusSeconds(10), null);
        putTrendActivity(
                tenantId, userId, UUID.randomUUID(), timezone.getId(), updatedAt, firstTrendDate.toString());

        mockMvc.perform(get("/api/analytics/trends")
                        .param("days", "90")
                        .header("Authorization", bearer(userId, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value(firstTrendDate.toString()))
                .andExpect(jsonPath("$[0].done").value(1));
    }

    @Test
    void trendsCanFilterActivitiesWithoutChangingUnfilteredResults() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID includedActivityId = UUID.randomUUID();
        LocalDate doneDate = LocalDate.now(ZoneId.of("UTC"));
        Instant updatedAt = Instant.now();
        putTrendActivity(tenantId, userId, includedActivityId, "UTC", updatedAt, doneDate.toString());
        putTrendActivity(tenantId, userId, UUID.randomUUID(), "UTC", updatedAt, doneDate.toString());
        String authorization = bearer(userId, tenantId);

        mockMvc.perform(get("/api/analytics/trends")
                        .param("days", "14")
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[13].done").value(2));
        mockMvc.perform(get("/api/analytics/trends")
                        .param("days", "14")
                        .param("activityId", includedActivityId.toString())
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[13].done").value(1));
    }

    @Test
    void cohortsGroupUsersBySignupWeek() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID caller = UUID.randomUUID();
        UUID firstUser = UUID.randomUUID();
        UUID secondUser = UUID.randomUUID();
        UUID thirdUser = UUID.randomUUID();
        UUID firstEvent = activityEvent(
                tenantId, firstUser, UUID.randomUUID(), "MISSED", "2026-11-24", "2026-11-24T10:00:00Z", "UTC");
        UUID secondEvent = activityEvent(
                tenantId, secondUser, UUID.randomUUID(), "MISSED", "2026-11-25", "2026-11-25T10:00:00Z", "UTC");
        UUID thirdEvent = activityEvent(
                tenantId, thirdUser, UUID.randomUUID(), "MISSED", "2026-11-16", "2026-11-16T10:00:00Z", "UTC");
        awaitProcessed(firstEvent);
        awaitProcessed(secondEvent);
        awaitProcessed(thirdEvent);

        mockMvc.perform(get("/api/analytics/cohorts").header("Authorization", bearer(caller, tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].weekOf").value("2026-11-16"))
                .andExpect(jsonPath("$[0].users").value(1))
                .andExpect(jsonPath("$[1].weekOf").value("2026-11-23"))
                .andExpect(jsonPath("$[1].users").value(2));
    }

    private UUID activityEvent(
            UUID tenantId,
            UUID userId,
            UUID activityId,
            String status,
            String loggedFor,
            String occurredAt,
            String timezone) throws Exception {
        UUID eventId = UUID.randomUUID();
        send(eventMessage("ActivityLogged", eventId, tenantId, userId, occurredAt, Map.of(
                "activityId", activityId,
                "status", status,
                "loggedFor", loggedFor,
                "occurredAt", occurredAt,
                "timezone", timezone)));
        return eventId;
    }

    private UUID challengeEvent(
            String type, UUID tenantId, UUID userId, UUID challengeId, UUID activityId, Instant occurredAt)
            throws Exception {
        UUID eventId = UUID.randomUUID();
        send(eventMessage(type, eventId, tenantId, userId, occurredAt.toString(), Map.of(
                "challengeId", challengeId, "activityId", activityId)));
        return eventId;
    }

    private static void awaitProcessed(UUID eventId) {
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(item("EVENT#" + eventId, "MARKER")).containsKey("expiresAt"));
    }

    private static void putTrendActivity(
            UUID tenantId, UUID userId, UUID activityId, String timezone, Instant updatedAt, String doneDate) {
        Map<String, AttributeValue> item = new java.util.HashMap<>(Map.of(
                "PK", AttributeValue.builder().s("TENANT#" + tenantId + "#USER#" + userId).build(),
                "SK", AttributeValue.builder().s("ACTIVITY#" + activityId).build(),
                "timezone", AttributeValue.builder().s(timezone).build(),
                "updatedAt", AttributeValue.builder().s(updatedAt.toString()).build()));
        if (doneDate != null) {
            item.put("doneDates", AttributeValue.builder().ss(doneDate).build());
        }
        try (DynamoDbClient client = dynamoDbClient()) {
            client.putItem(request -> request.tableName(TABLE).item(item));
        }
    }

    private String bearer(UUID userId, UUID tenantId) {
        Instant issuedAt = Instant.now();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .subject(userId.toString())
                        .issuedAt(issuedAt)
                        .expiresAt(issuedAt.plusSeconds(3600))
                        .claim("tenant_id", tenantId.toString())
                        .claim("roles", List.of("USER"))
                        .build())).getTokenValue();
    }

    private static String eventMessage(
            String type, UUID eventId, UUID tenantId, UUID userId, String occurredAt, Map<String, Object> payload)
            throws Exception {
        Map<String, Object> detail = Map.of(
                "eventId", eventId,
                "type", type,
                "version", 1,
                "tenantId", tenantId,
                "userId", userId,
                "occurredAt", occurredAt,
                "source", "ActivityLogged".equals(type) ? "habitloop.activity" : "habitloop.challenge",
                "payload", payload);
        return OBJECT_MAPPER.writeValueAsString(Map.of("detail-type", type, "detail", detail));
    }

    private static void send(String message) {
        try (SqsClient client = sqsClient()) {
            client.sendMessage(SendMessageRequest.builder().queueUrl(queueUrl).messageBody(message).build());
        }
    }

    private static Map<String, AttributeValue> item(String pk, String sk) {
        try (DynamoDbClient client = dynamoDbClient()) {
            return client.getItem(request -> request.tableName(TABLE)
                            .key(Map.of(
                                    "PK", AttributeValue.builder().s(pk).build(),
                                    "SK", AttributeValue.builder().s(sk).build()))
                            .consistentRead(true))
                    .item();
        }
    }

    private static void createResources() {
        try (SqsClient sqs = sqsClient(); DynamoDbClient dynamoDb = dynamoDbClient()) {
            queueUrl = sqs.createQueue(CreateQueueRequest.builder().queueName(QUEUE).build()).queueUrl();
            dynamoDb.createTable(CreateTableRequest.builder()
                    .tableName(TABLE)
                    .attributeDefinitions(
                            AttributeDefinition.builder().attributeName("PK").attributeType(ScalarAttributeType.S).build(),
                            AttributeDefinition.builder().attributeName("SK").attributeType(ScalarAttributeType.S).build())
                    .keySchema(
                            KeySchemaElement.builder().attributeName("PK").keyType(KeyType.HASH).build(),
                            KeySchemaElement.builder().attributeName("SK").keyType(KeyType.RANGE).build())
                    .billingMode(BillingMode.PAY_PER_REQUEST)
                    .build());
        }
    }

    private static SqsClient sqsClient() {
        return SqsClient.builder()
                .endpointOverride(LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.SQS))
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(credentials())
                .build();
    }

    private static DynamoDbClient dynamoDbClient() {
        return DynamoDbClient.builder()
                .endpointOverride(LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.DYNAMODB))
                .region(Region.of(LOCALSTACK.getRegion()))
                .credentialsProvider(credentials())
                .build();
    }

    private static StaticCredentialsProvider credentials() {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey()));
    }
}
