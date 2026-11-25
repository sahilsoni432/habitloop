package com.habitloop.recommendation.infrastructure.client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.common.web.CorrelationIdFilter;
import com.habitloop.recommendation.application.ActivitySummary;
import com.habitloop.recommendation.application.ActivityTiming;
import com.habitloop.recommendation.application.AnalyticsServiceClient;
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
public class AnalyticsRestClient implements AnalyticsServiceClient {

    private final RestClient restClient;

    public AnalyticsRestClient(@Qualifier("analyticsServiceRestClient") RestClient analyticsRestClient) {
        this.restClient = analyticsRestClient;
    }

    @Override
    public List<ActivitySummary> summaries(String accessToken) {
        try {
            return withCallerHeaders(restClient.get().uri("/api/analytics/summary"), accessToken)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientResponseException exception) {
            throw gatewayFailure(exception, "Unable to load activity summaries.");
        } catch (ResourceAccessException exception) {
            throw gatewayFailure(exception, "Unable to load activity summaries.");
        }
    }

    @Override
    public Optional<ActivityTiming> timing(UUID activityId, String accessToken) {
        try {
            ActivityTiming timing = withCallerHeaders(
                            restClient.get().uri("/api/analytics/activities/{id}/timing", activityId), accessToken)
                    .retrieve()
                    .body(ActivityTiming.class);
            return Optional.ofNullable(timing);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw gatewayFailure(exception, "Unable to load activity timing.");
        } catch (ResourceAccessException exception) {
            throw gatewayFailure(exception, "Unable to load activity timing.");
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

    private static ResponseStatusException gatewayFailure(Exception exception, String message) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message, exception);
    }
}
