package com.habitloop.challenge.api;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.habitloop.challenge.infrastructure.client.ActivityClient;
import com.habitloop.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class ActivityClientTest {

    @Test
    void forwardsCallerJwtToActivityService() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://activity.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://activity.test/api/activities/activity-1"))
                .andExpect(header("Authorization", "Bearer caller-jwt"))
                .andExpect(header(CorrelationIdFilter.HEADER_NAME, "request-correlation"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        try {
            MDC.put("correlationId", "request-correlation");
            new ActivityClient(builder.build()).verifyOwnership("activity-1", "caller-jwt");
        } finally {
            MDC.remove("correlationId");
        }

        server.verify();
    }

    @Test
    void unknownActivityBecomesBadRequest() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://activity.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://activity.test/api/activities/activity-1"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> new ActivityClient(builder.build())
                        .verifyOwnership("activity-1", "caller-jwt"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Unknown activity");

        server.verify();
    }
}
