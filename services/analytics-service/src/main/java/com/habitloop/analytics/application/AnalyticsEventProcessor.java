package com.habitloop.analytics.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.habitloop.analytics.infrastructure.persistence.AnalyticsStore;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

@Service
public class AnalyticsEventProcessor {

    private static final long MARKER_TTL_SECONDS = 30L * 24 * 60 * 60;
    private static final int MAX_ACTIVITY_RETRIES = 8;

    private final DynamoDbClient dynamoDb;
    private final AnalyticsStore store;

    public AnalyticsEventProcessor(DynamoDbClient dynamoDb, AnalyticsStore store) {
        this.dynamoDb = dynamoDb;
        this.store = store;
    }

    public void activityLogged(
            UUID eventId,
            UUID tenantId,
            UUID userId,
            UUID activityId,
            String status,
            LocalDate loggedFor,
            Instant occurredAt,
            String timezone) {
        ZoneId zone = ZoneId.of(timezone);
        int hour = occurredAt.atZone(zone).getHour();
        String activityPk = userPk(tenantId, userId);
        String activitySk = "ACTIVITY#" + activityId;

        for (int attempt = 0; attempt < MAX_ACTIVITY_RETRIES; attempt++) {
            if (isProcessed(eventId)) {
                return;
            }
            Map<String, AttributeValue> existing = store.get(activityPk, activitySk).orElse(Map.of());
            long version = number(existing.get("version"), 0L);
            Set<String> doneDates = stringSet(existing.get("doneDates"));
            Map<String, AttributeValue> hourCounts = mapValue(existing.get("hourCounts"));
            List<String> adds = new ArrayList<>();
            List<String> deletes = new ArrayList<>();
            Map<String, String> names = new HashMap<>(Map.of(
                    "#version", "version",
                    "#hours", "hourCounts",
                    "#tz", "timezone",
                    "#updatedAt", "updatedAt"));
            Map<String, AttributeValue> values = new HashMap<>();

            if ("DONE".equals(status)) {
                adds.add("#done :done");
                names.put("#done", "doneDates");
                values.put(":done", AttributeValue.builder().ss(loggedFor.toString()).build());
                deletes.add("#missed :done");
                names.put("#missed", "missedDates");
                String hourKey = Integer.toString(hour);
                long count = number(hourCounts.get(hourKey), 0L);
                hourCounts.put(hourKey, AttributeValue.builder().n(Long.toString(count + 1)).build());
            } else if ("MISSED".equals(status) && !doneDates.contains(loggedFor.toString())) {
                adds.add("#missed :missed");
                names.put("#missed", "missedDates");
                values.put(":missed", AttributeValue.builder().ss(loggedFor.toString()).build());
            }

            values.put(":newVersion", AttributeValue.builder().n(Long.toString(version + 1)).build());
            values.put(":hours", AttributeValue.builder().m(hourCounts).build());
            values.put(":timezone", AttributeValue.builder().s(timezone).build());
            values.put(":updatedAt", AttributeValue.builder().s(Instant.now().toString()).build());
            if (!existing.isEmpty()) {
                values.put(":version", AttributeValue.builder().n(Long.toString(version)).build());
            }

            String condition = existing.isEmpty() ? "attribute_not_exists(#version)" : "#version = :version";
            String updateExpression =
                    "SET #hours = :hours, #tz = :timezone, #version = :newVersion, #updatedAt = :updatedAt"
                            + (adds.isEmpty() ? "" : " ADD " + String.join(", ", adds))
                            + (deletes.isEmpty() ? "" : " DELETE " + String.join(", ", deletes));
            Update activityUpdate = Update.builder()
                    .tableName(store.tableName())
                    .key(AnalyticsStore.key(activityPk, activitySk))
                    .updateExpression(updateExpression)
                    .conditionExpression(condition)
                    .expressionAttributeNames(names)
                    .expressionAttributeValues(values)
                    .build();
            TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
                    .transactItems(
                            marker(eventId),
                            TransactWriteItem.builder().update(activityUpdate).build(),
                            firstSeenUpdate(tenantId, userId, loggedFor))
                    .build();
            try {
                dynamoDb.transactWriteItems(request);
                return;
            } catch (TransactionCanceledException exception) {
                if (isProcessed(eventId)) {
                    return;
                }
            }
        }
        throw new IllegalStateException("Activity analytics update could not be committed after concurrent updates.");
    }

    public void challengeChanged(
            UUID eventId,
            UUID tenantId,
            UUID userId,
            UUID challengeId,
            UUID activityId,
            Instant occurredAt,
            boolean joined) {
        String pk = challengePk(tenantId, challengeId);
        String sk = "MEMBER#" + userId;
        long changedAt = epochNanos(occurredAt);
        Map<String, String> expressionNames = new HashMap<>(Map.of(
                "#nanos", "lastChangeNanos",
                "#lastChange", "lastChangeAt",
                "#activity", "activityId",
                "#left", "leftAt"));
        if (joined) {
            expressionNames.put("#joined", "joinedAt");
        }
        Update.Builder update = Update.builder()
                .tableName(store.tableName())
                .key(AnalyticsStore.key(pk, sk))
                .conditionExpression("attribute_not_exists(#nanos) OR #nanos < :changedAt")
                .expressionAttributeNames(expressionNames)
                .expressionAttributeValues(Map.of(
                        ":changedAt", AttributeValue.builder().n(Long.toString(changedAt)).build(),
                        ":occurredAt", AttributeValue.builder().s(occurredAt.toString()).build(),
                        ":activityId", AttributeValue.builder().s(activityId.toString()).build()));
        if (joined) {
            update.updateExpression("SET #activity = :activityId, #joined = :occurredAt, #lastChange = :occurredAt, #nanos = :changedAt REMOVE #left");
        } else {
            update.updateExpression("SET #activity = :activityId, #left = :occurredAt, #lastChange = :occurredAt, #nanos = :changedAt");
        }

        try {
            dynamoDb.transactWriteItems(TransactWriteItemsRequest.builder()
                    .transactItems(
                            marker(eventId),
                            TransactWriteItem.builder().update(update.build()).build())
                    .build());
        } catch (TransactionCanceledException exception) {
            if (isProcessed(eventId)) {
                return;
            }
            Map<String, AttributeValue> current = store.get(pk, sk).orElse(Map.of());
            long lastChanged = number(current.get("lastChangeNanos"), Long.MIN_VALUE);
            if (lastChanged >= changedAt) {
                markProcessed(eventId);
                return;
            }
            throw exception;
        }
    }

    private TransactWriteItem firstSeenUpdate(UUID tenantId, UUID userId, LocalDate firstSeenDate) {
        Update update = Update.builder()
                .tableName(store.tableName())
                .key(AnalyticsStore.key("TENANT#" + tenantId + "#USERS", "USER#" + userId))
                .updateExpression("SET #firstSeen = if_not_exists(#firstSeen, :firstSeen)")
                .expressionAttributeNames(Map.of("#firstSeen", "firstSeenDate"))
                .expressionAttributeValues(Map.of(
                        ":firstSeen", AttributeValue.builder().s(firstSeenDate.toString()).build()))
                .build();
        return TransactWriteItem.builder().update(update).build();
    }

    private TransactWriteItem marker(UUID eventId) {
        Map<String, AttributeValue> item = new HashMap<>(AnalyticsStore.key("EVENT#" + eventId, "MARKER"));
        item.put("expiresAt", AttributeValue.builder()
                .n(Long.toString(Instant.now().getEpochSecond() + MARKER_TTL_SECONDS))
                .build());
        return TransactWriteItem.builder()
                .put(Put.builder()
                        .tableName(store.tableName())
                        .item(item)
                        .conditionExpression("attribute_not_exists(PK)")
                        .build())
                .build();
    }

    private boolean isProcessed(UUID eventId) {
        return store.get("EVENT#" + eventId, "MARKER").isPresent();
    }

    private void markProcessed(UUID eventId) {
        if (isProcessed(eventId)) {
            return;
        }
        try {
            dynamoDb.transactWriteItems(TransactWriteItemsRequest.builder()
                    .transactItems(marker(eventId))
                    .build());
        } catch (TransactionCanceledException exception) {
            if (!isProcessed(eventId)) {
                throw exception;
            }
        }
    }

    private static String userPk(UUID tenantId, UUID userId) {
        return "TENANT#" + tenantId + "#USER#" + userId;
    }

    private static String challengePk(UUID tenantId, UUID challengeId) {
        return "TENANT#" + tenantId + "#CHALLENGE#" + challengeId;
    }

    private static long epochNanos(Instant instant) {
        return Math.addExact(Math.multiplyExact(instant.getEpochSecond(), 1_000_000_000L), instant.getNano());
    }

    private static long number(AttributeValue value, long fallback) {
        return value == null || value.n() == null ? fallback : Long.parseLong(value.n());
    }

    private static Set<String> stringSet(AttributeValue value) {
        return value == null || value.ss() == null ? new HashSet<>() : new HashSet<>(value.ss());
    }

    private static Map<String, AttributeValue> mapValue(AttributeValue value) {
        return value == null || value.m() == null ? new HashMap<>() : new HashMap<>(value.m());
    }
}
