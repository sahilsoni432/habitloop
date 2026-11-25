package com.habitloop.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalTime;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.recommendation.api.JwtTestConfiguration;
import com.habitloop.recommendation.application.ActivityData;
import com.habitloop.recommendation.application.ActivityServiceClient;
import com.habitloop.recommendation.application.ActivitySummary;
import com.habitloop.recommendation.application.ActivityTiming;
import com.habitloop.recommendation.application.AnalyticsServiceClient;
import com.habitloop.recommendation.application.ProposedSchedule;
import com.habitloop.recommendation.application.RecommendationService;
import com.habitloop.recommendation.domain.ScheduleFrequency;
import com.habitloop.recommendation.domain.RecommendationStatus;
import com.habitloop.recommendation.infrastructure.persistence.RecommendationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties = "HABITLOOP_JWT_SECRET=01234567890123456789012345678901")
@AutoConfigureMockMvc
@Import(JwtTestConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class RecommendationServiceApplicationIT {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private RecommendationRepository recommendationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private ActivityServiceClient activityClient;

    @MockBean
    private AnalyticsServiceClient analyticsClient;

    @BeforeEach
    void setUp() {
        reset(activityClient, analyticsClient);
        jdbcTemplate.update("DELETE FROM recommendations");
    }

    @Test
    void downstream503LeavesPendingAndRetryAcceptsIdempotently() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        stubLowFrequencyActivity(activityId);
        String token = token(userId, tenantId);
        UUID recommendationId = refreshRecommendation(token);
        String otherTenantToken = token(userId, UUID.randomUUID());
        mockMvc.perform(get("/api/recommendations").header("Authorization", "Bearer " + otherTenantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/recommendations/{id}/accept", recommendationId)
                        .header("Authorization", "Bearer " + otherTenantToken))
                .andExpect(status().isNotFound());

        doThrow(new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Unable to update the activity schedule.",
                        new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE)))
                .when(activityClient)
                .updateSchedule(any(UUID.class), any(ProposedSchedule.class), anyString());
        mockMvc.perform(post("/api/recommendations/{id}/accept", recommendationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadGateway());
        verify(activityClient).updateSchedule(any(UUID.class), any(ProposedSchedule.class), anyString());
        mockMvc.perform(get("/api/recommendations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        reset(activityClient);
        mockMvc.perform(post("/api/recommendations/{id}/accept", recommendationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mockMvc.perform(post("/api/recommendations/{id}/accept", recommendationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        verify(activityClient, times(1))
                .updateSchedule(any(UUID.class), any(ProposedSchedule.class), anyString());
    }

    @Test
    void dismissedRecommendationIsNotRecreatedAndCannotBeAccepted() throws Exception {
        UUID activityId = UUID.randomUUID();
        String token = token(UUID.randomUUID(), UUID.randomUUID());
        stubLowFrequencyActivity(activityId);
        UUID recommendationId = refreshRecommendation(token);

        mockMvc.perform(post("/api/recommendations/{id}/dismiss", recommendationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"));
        mockMvc.perform(post("/api/recommendations/refresh")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/recommendations/{id}/accept", recommendationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
    }

    @Test
    void concurrentRefreshesLeaveExactlyOnePendingRecommendation() throws Exception {
        UUID activityId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        CountDownLatch bothRefreshesStarted = new CountDownLatch(2);
        when(activityClient.activities(anyString())).thenAnswer(invocation -> {
            bothRefreshesStarted.countDown();
            if (!bothRefreshesStarted.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Refresh calls did not overlap.");
            }
            return List.of(activity(activityId, LocalTime.of(8, 0)));
        });
        when(analyticsClient.summaries(anyString())).thenReturn(List.of(
                new ActivitySummary(activityId, 2, 6, 0.25, 0, 2)));
        when(analyticsClient.timing(any(UUID.class), anyString())).thenReturn(Optional.empty());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> recommendationService.refresh(tenantId, userId, "test-token"));
            var second = executor.submit(() -> recommendationService.refresh(tenantId, userId, "test-token"));
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        var recommendations =
                recommendationRepository.findAllByTenantIdAndUserIdOrderByCreatedAtDesc(tenantId, userId);
        assertThat(recommendations).hasSize(1);
        assertThat(recommendations.get(0).getStatus()).isEqualTo(RecommendationStatus.PENDING);
    }

    @Test
    void refreshUpdatesTheProposalOfAnExistingPendingRecommendation() throws Exception {
        UUID activityId = UUID.randomUUID();
        String token = token(UUID.randomUUID(), UUID.randomUUID());
        when(activityClient.activities(anyString())).thenReturn(List.of(activity(activityId, LocalTime.of(18, 0))));
        when(analyticsClient.summaries(anyString())).thenReturn(List.of());
        when(analyticsClient.timing(any(UUID.class), anyString()))
                .thenReturn(
                        Optional.of(new ActivityTiming(Map.of(8, 4L, 9, 3L), "UTC")),
                        Optional.of(new ActivityTiming(Map.of(10, 4L, 11, 3L), "UTC")));

        UUID firstId = refreshRecommendation(token);
        MvcResult refreshedResult = mockMvc.perform(post("/api/recommendations/refresh")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(firstId.toString()))
                .andExpect(jsonPath("$[0].proposed.preferredTime").value("10:00:00"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andReturn();
        assertThat(objectMapper.readTree(refreshedResult.getResponse().getContentAsString()).size()).isEqualTo(1);
    }

    @Test
    void rejectsRequestsWithoutAToken() throws Exception {
        mockMvc.perform(get("/api/recommendations")).andExpect(status().isUnauthorized());
    }

    private void stubLowFrequencyActivity(UUID activityId) {
        when(activityClient.activities(anyString()))
                .thenReturn(List.of(activity(activityId, LocalTime.of(8, 0))));
        when(analyticsClient.summaries(anyString()))
                .thenReturn(List.of(new ActivitySummary(activityId, 2, 6, 0.25, 0, 2)));
        when(analyticsClient.timing(any(UUID.class), anyString())).thenReturn(Optional.empty());
    }

    private ActivityData activity(UUID activityId, LocalTime preferredTime) {
        return new ActivityData(
                activityId,
                ScheduleFrequency.DAILY,
                List.of(1, 2, 3, 4, 5, 6, 7),
                preferredTime,
                "UTC",
                "ACTIVE");
    }

    private UUID refreshRecommendation(String token) throws Exception {
        String response = mockMvc.perform(post("/api/recommendations/refresh")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get(0).get("id").asText());
    }

    private String token(UUID userId, UUID tenantId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("habitloop")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .subject(userId.toString())
                .claim("tenant_id", tenantId.toString())
                .claim("roles", List.of("USER"))
                .build();
        return jwtEncoder
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
