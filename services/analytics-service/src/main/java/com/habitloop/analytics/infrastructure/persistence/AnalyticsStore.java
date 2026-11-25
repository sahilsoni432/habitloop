package com.habitloop.analytics.infrastructure.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

@Repository
public class AnalyticsStore {

    public static final String PK = "PK";
    public static final String SK = "SK";

    private final DynamoDbClient dynamoDb;
    private final String tableName;

    public AnalyticsStore(
            DynamoDbClient dynamoDb, @Value("${habitloop.analytics.table:habitloop-analytics}") String tableName) {
        this.dynamoDb = dynamoDb;
        this.tableName = tableName;
    }

    public Optional<Map<String, AttributeValue>> get(String partitionKey, String sortKey) {
        Map<String, AttributeValue> item = dynamoDb.getItem(GetItemRequest.builder()
                        .tableName(tableName)
                        .key(key(partitionKey, sortKey))
                        .consistentRead(true)
                        .build())
                .item();
        return item.isEmpty() ? Optional.empty() : Optional.of(item);
    }

    public List<Map<String, AttributeValue>> query(String partitionKey) {
        List<Map<String, AttributeValue>> items = new ArrayList<>();
        Map<String, AttributeValue> startKey = null;
        do {
            var builder = QueryRequest.builder()
                    .tableName(tableName)
                    .keyConditionExpression("#pk = :pk")
                    .expressionAttributeNames(Map.of("#pk", PK))
                    .expressionAttributeValues(Map.of(":pk", AttributeValue.builder().s(partitionKey).build()))
                    .consistentRead(true);
            if (startKey != null && !startKey.isEmpty()) {
                builder.exclusiveStartKey(startKey);
            }
            var response = dynamoDb.query(builder.build());
            items.addAll(response.items());
            startKey = response.lastEvaluatedKey();
        } while (startKey != null && !startKey.isEmpty());
        return items;
    }

    public String tableName() {
        return tableName;
    }

    public static Map<String, AttributeValue> key(String partitionKey, String sortKey) {
        Map<String, AttributeValue> key = new HashMap<>();
        key.put(PK, AttributeValue.builder().s(partitionKey).build());
        key.put(SK, AttributeValue.builder().s(sortKey).build());
        return key;
    }
}
