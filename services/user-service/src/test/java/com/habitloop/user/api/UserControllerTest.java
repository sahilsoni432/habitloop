package com.habitloop.user.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.common.config.HabitLoopAutoConfiguration;
import com.habitloop.user.application.UpdateProfileRequest;
import com.habitloop.user.application.UserProfileResponse;
import com.habitloop.user.application.UserProfileService;
import com.habitloop.user.config.JwtConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(value = UserController.class, properties = {
    "HABITLOOP_JWT_SECRET=01234567890123456789012345678901",
    "habitloop.security.public-paths=/api/auth/**,/v3/api-docs/**,/swagger-ui/**"
})
@Import({JwtConfiguration.class, HabitLoopAutoConfiguration.class})
class UserControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TENANT_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserProfileService userProfileService;

    @Test
    void getProfileUsesAuthenticatedUserAndTenantClaims() throws Exception {
        when(userProfileService.getProfile(TENANT_ID, USER_ID.toString())).thenReturn(
                new UserProfileResponse(USER_ID, TENANT_ID, "person@example.com", "Person", "UTC", Instant.now()));

        mockMvc.perform(get("/api/users/me")
                        .with(jwt().jwt(token -> token.subject(USER_ID.toString())
                                .claim("tenant_id", TENANT_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.tenantId").value(TENANT_ID.toString()))
                .andExpect(jsonPath("$.email").value("person@example.com"));
    }

    @Test
    void updateProfilePassesAuthenticatedScopeAndValidatedRequest() throws Exception {
        when(userProfileService.updateProfile(eq(TENANT_ID), eq(USER_ID.toString()), any(UpdateProfileRequest.class)))
                .thenReturn(new UserProfileResponse(
                        USER_ID, TENANT_ID, "person@example.com", "New Name", "America/New_York", Instant.now()));

        mockMvc.perform(put("/api/users/me")
                        .with(jwt().jwt(token -> token.subject(USER_ID.toString())
                                .claim("tenant_id", TENANT_ID.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "New Name",
                                  "timezone": "America/New_York"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("New Name"))
                .andExpect(jsonPath("$.timezone").value("America/New_York"));

        verify(userProfileService).updateProfile(eq(TENANT_ID), eq(USER_ID.toString()), any(UpdateProfileRequest.class));
    }

    @Test
    void profileRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
    }
}
