package com.habitloop.challenge.api;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.habitloop.challenge.application.ChallengeService;
import com.habitloop.common.config.HabitLoopAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = ChallengeController.class,
        properties = {
            "HABITLOOP_JWT_SECRET=01234567890123456789012345678901",
            "habitloop.security.public-paths=/v3/api-docs/**,/swagger-ui/**"
        })
@Import({HabitLoopAutoConfiguration.class, JwtTestConfiguration.class})
class ChallengeSecurityWebTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockBean
    private ChallengeService challengeService;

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
        when(challengeService.list(TENANT_ID, USER_ID)).thenReturn(List.of());
    }

    @Test
    void protectedFeedRequiresJwtAndUsesValidatedTenantAndUserClaims() throws Exception {
        mockMvc.perform(get("/api/challenges")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/challenges").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        verify(challengeService).list(TENANT_ID, USER_ID);
    }
}
