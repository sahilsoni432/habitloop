package com.habitloop.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsResponseStatusExceptionToProblemDetail() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/activities/act_missing");

        ProblemDetail result = handler.handleResponseStatus(
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found."), request);

        assertThat(result.getStatus()).isEqualTo(404);
        assertThat(result.getDetail()).isEqualTo("Activity not found.");
        assertThat(result.getInstance()).hasToString("/api/activities/act_missing");
    }

    @Test
    void hidesUnexpectedExceptionDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/activities");

        ProblemDetail result = handler.handleUnexpected(new IllegalStateException("internal detail"), request);

        assertThat(result.getStatus()).isEqualTo(500);
        assertThat(result.getDetail()).isEqualTo("An unexpected error occurred.");
        assertThat(result.getDetail()).doesNotContain("internal detail");
    }
}
