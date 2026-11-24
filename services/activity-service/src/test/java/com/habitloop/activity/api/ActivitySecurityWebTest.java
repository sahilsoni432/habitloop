package com.habitloop.activity.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.habitloop.activity.application.ActivityResponse;
import com.habitloop.activity.application.ActivityService;
import com.habitloop.activity.application.CreateActivityRequest;
import com.habitloop.activity.domain.ActivityFrequency;
import com.habitloop.activity.domain.ActivityStatus;
import com.habitloop.common.config.HabitLoopAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = ActivityController.class,
        properties = {
            "HABITLOOP_JWT_SECRET=01234567890123456789012345678901",
            "habitloop.security.public-paths=/v3/api-docs/**,/swagger-ui/**"
        })
@Import({HabitLoopAutoConfiguration.class, JwtTestConfiguration.class})
class ActivitySecurityWebTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockBean
    private ActivityService activityService;

    private String accessToken;

    @BeforeEach
    void setUp() {
        Instant issuedAt = Instant.now();
        accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .subject(USER_ID.toString())
                        .issuedAt(issuedAt)
                        .expiresAt(issuedAt.plusSeconds(3600))
                        .claim("tenant_id", TENANT_ID.toString())
                        .claim("roles", List.of("USER"))
                        .build())).getTokenValue();
        when(activityService.create(any(), any(), any())).thenReturn(new ActivityResponse(
                UUID.randomUUID(),
                TENANT_ID,
                USER_ID,
                "Walk",
                null,
                ActivityFrequency.DAILY,
                List.of(),
                LocalTime.NOON,
                "UTC",
                ActivityStatus.ACTIVE,
                issuedAt,
                issuedAt));
    }

    @Test
    void protectedEndpointRequiresAndUsesValidatedJwtClaims() throws Exception {
        mockMvc.perform(get("/api/activities"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/activities")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Walk",
                                  "frequency": "DAILY",
                                  "daysOfWeek": [],
                                  "preferredTime": "12:00:00",
                                  "timezone": "UTC"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tenantId").value(TENANT_ID.toString()))
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()));

        verify(activityService).create(
                org.mockito.ArgumentMatchers.eq(TENANT_ID),
                org.mockito.ArgumentMatchers.eq(USER_ID),
                any(CreateActivityRequest.class));
    }
}
