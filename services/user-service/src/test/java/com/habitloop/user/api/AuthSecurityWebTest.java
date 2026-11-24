package com.habitloop.user.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.common.config.HabitLoopAutoConfiguration;
import com.habitloop.user.application.AuthService;
import com.habitloop.user.application.LoginRequest;
import com.habitloop.user.application.TokenResponse;
import com.habitloop.user.application.UserProfileResponse;
import com.habitloop.user.application.UserProfileService;
import com.habitloop.user.config.JwtConfiguration;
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
        controllers = {AuthController.class, UserController.class},
        properties = {
            "HABITLOOP_JWT_SECRET=01234567890123456789012345678901",
            "habitloop.security.public-paths=/api/auth/**,/v3/api-docs/**,/swagger-ui/**"
        })
@Import({JwtConfiguration.class, HabitLoopAutoConfiguration.class})
class AuthSecurityWebTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockBean
    private AuthService authService;

    @MockBean
    private UserProfileService userProfileService;

    private String accessToken;

    @BeforeEach
    void setUp() {
        Instant issuedAt = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(USER_ID.toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(3600))
                .claim("tenant_id", TENANT_ID.toString())
                .claim("roles", java.util.List.of("USER"))
                .build();
        accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        when(authService.login(any(LoginRequest.class))).thenReturn(new TokenResponse(accessToken, 3600));
        when(userProfileService.getProfile(TENANT_ID, USER_ID.toString())).thenReturn(
                new UserProfileResponse(USER_ID, TENANT_ID, "person@example.com", "Person", "UTC", issuedAt));
    }

    @Test
    void loginIsPublicAndProfileRequiresAndUsesValidatedJwt() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantSlug": "habitloop",
                                  "email": "person@example.com",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value(accessToken));

        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.tenantId").value(TENANT_ID.toString()));
    }
}
