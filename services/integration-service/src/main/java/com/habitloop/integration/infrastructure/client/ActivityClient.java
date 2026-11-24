package com.habitloop.integration.infrastructure.client;

import com.habitloop.common.web.CorrelationIdFilter;
import com.habitloop.integration.application.ActivityOwnershipVerifier;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ActivityClient implements ActivityOwnershipVerifier {

    private final RestClient restClient;

    public ActivityClient(RestClient activityRestClient) {
        this.restClient = activityRestClient;
    }

    @Override
    public void verifyOwnership(String activityId, String accessToken) {
        try {
            RestClient.RequestHeadersSpec<?> request = restClient.get()
                    .uri("/api/activities/{id}", activityId)
                    .header("Authorization", "Bearer " + accessToken);
            String correlationId = MDC.get("correlationId");
            if (correlationId != null) {
                request.header(CorrelationIdFilter.HEADER_NAME, correlationId);
            }
            request.retrieve().toBodilessEntity();
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown activity");
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Unable to verify activity ownership.", exception);
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Unable to verify activity ownership.", exception);
        }
    }
}
