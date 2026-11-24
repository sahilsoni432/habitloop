package com.habitloop.normalizer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

public class LocalSqsRunner {

    private static final Logger LOGGER = Logger.getLogger(LocalSqsRunner.class.getName());

    public static void main(String[] args) throws Exception {
        String queueUrl = requiredEnvironment("NORMALIZER_QUEUE_URL");
        String endpoint = System.getenv("AWS_ENDPOINT_URL");
        Region region = Region.of(System.getenv().getOrDefault("AWS_REGION", "us-east-1"));
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

        SqsClient sqsClient = sqsClient(endpoint, region);
        EventBridgeClient eventBridgeClient = eventBridgeClient(endpoint, region);
        EventNormalizer normalizer = new EventNormalizer(
                objectMapper, eventBridgeClient, System.getenv().getOrDefault("EVENT_BUS_NAME", "habitloop-bus"));
        while (!Thread.currentThread().isInterrupted()) {
            List<Message> messages = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .maxNumberOfMessages(10)
                            .waitTimeSeconds(20)
                            .build())
                    .messages();
            for (Message message : messages) {
                try {
                    JsonNode event = objectMapper.readTree(message.body());
                    normalizer.handle(event);
                    sqsClient.deleteMessage(DeleteMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .receiptHandle(message.receiptHandle())
                            .build());
                } catch (RuntimeException | java.io.IOException exception) {
                    LOGGER.log(Level.WARNING, "Normalizer message was not deleted; it will be retried.", exception);
                }
            }
        }
    }

    private static SqsClient sqsClient(String endpoint, Region region) {
        var builder = SqsClient.builder().region(region);
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        } else {
            builder.credentialsProvider(DefaultCredentialsProvider.create());
        }
        return builder.build();
    }

    private static EventBridgeClient eventBridgeClient(String endpoint, Region region) {
        var builder = EventBridgeClient.builder().region(region);
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        } else {
            builder.credentialsProvider(DefaultCredentialsProvider.create());
        }
        return builder.build();
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be configured.");
        }
        return value;
    }
}
