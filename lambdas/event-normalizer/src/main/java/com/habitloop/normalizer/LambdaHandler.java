package com.habitloop.normalizer;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.Map;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;

public class LambdaHandler implements RequestHandler<Map<String, Object>, Void> {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper().findAndRegisterModules();
    private final EventNormalizer eventNormalizer;

    public LambdaHandler() {
        String endpoint = System.getenv("AWS_ENDPOINT_URL");
        var clientBuilder = EventBridgeClient.builder()
                .region(Region.of(System.getenv().getOrDefault("AWS_REGION", "us-east-1")));
        if (endpoint != null && !endpoint.isBlank()) {
            clientBuilder.endpointOverride(URI.create(endpoint))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        this.eventNormalizer = new EventNormalizer(
                OBJECT_MAPPER,
                clientBuilder.build(),
                System.getenv().getOrDefault("EVENT_BUS_NAME", "habitloop-bus"));
    }

    @Override
    public Void handleRequest(Map<String, Object> event, Context context) {
        JsonNode eventNode = OBJECT_MAPPER.valueToTree(event);
        eventNormalizer.handle(eventNode);
        return null;
    }
}
