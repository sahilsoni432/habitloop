package com.habitloop.recommendation.infrastructure.client;

import java.util.List;
import java.util.UUID;

import com.habitloop.common.web.CorrelationIdFilter;
import com.habitloop.recommendation.application.ActivityData;
import com.habitloop.recommendation.application.ActivityServiceClient;
import com.habitloop.recommendation.application.ProposedSchedule;
import org.slf4j.MDC;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ActivityRestClient implements ActivityServiceClient {

    private final RestClient restClient;

    public ActivityRestClient(@Qualifier("activityServiceRestClient") RestClient activityRestClient) {
        this.restClient = activityRestClient;
    }

    @Override
    public List<ActivityData> activities(String accessToken) {
        try {
            return withCallerHeaders(restClient.get().uri("/api/activities"), accessToken)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientResponseException exception) {
            throw downstreamFailure(exception, "Unable to load activities.");
        } catch (ResourceAccessException exception) {
            throw gatewayFailure(exception, "Unable to load activities.");
        }
    }

    @Override
    public void updateSchedule(UUID activityId, ProposedSchedule schedule, String accessToken) {
        try {
            RestClient.RequestHeadersSpec<?> request =
                    restClient.patch().uri("/api/activities/{id}/schedule", activityId).body(schedule);
            withCallerHeaders(request, accessToken).retrieve().toBodilessEntity();
        } catch (RestClientResponseException exception) {
            throw downstreamFailure(exception, "Unable to update the activity schedule.");
        } catch (ResourceAccessException exception) {
            throw gatewayFailure(exception, "Unable to update the activity schedule.");
        }
    }

    private static RestClient.RequestHeadersSpec<?> withCallerHeaders(
            RestClient.RequestHeadersSpec<?> request, String accessToken) {
        request.header("Authorization", "Bearer " + accessToken);
        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            request.header(CorrelationIdFilter.HEADER_NAME, correlationId);
        }
        return request;
    }

    private static ResponseStatusException downstreamFailure(
            RestClientResponseException exception, String message) {
        if (exception.getStatusCode().value() == 404) {
            return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Activity not found. IDs look like UUIDs.");
        }
        return gatewayFailure(exception, message);
    }

    private static ResponseStatusException gatewayFailure(Exception exception, String message) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message, exception);
    }
}
