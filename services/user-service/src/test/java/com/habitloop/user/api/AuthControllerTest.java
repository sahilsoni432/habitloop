package com.habitloop.user.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.habitloop.user.application.AuthService;
import com.habitloop.user.application.LoginRequest;
import com.habitloop.user.application.SignupRequest;
import com.habitloop.user.application.TokenResponse;
import com.habitloop.common.config.HabitLoopAutoConfiguration;
import com.habitloop.user.config.JwtConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@WebMvcTest(value = AuthController.class, properties = {
    "HABITLOOP_JWT_SECRET=01234567890123456789012345678901",
    "habitloop.security.public-paths=/api/auth/**,/v3/api-docs/**,/swagger-ui/**"
})
@Import({JwtConfiguration.class, HabitLoopAutoConfiguration.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    @Test
    void signupValidatesInputAndReturnsToken() throws Exception {
        when(authService.signup(any(SignupRequest.class))).thenReturn(new TokenResponse("token-value", 3600));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantSlug": "habitloop",
                                  "tenantName": "HabitLoop",
                                  "email": "person@example.com",
                                  "password": "password123",
                                  "displayName": "Person",
                                  "timezone": "UTC"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("token-value"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }

    @Test
    void invalidSignupReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantSlug": "",
                                  "email": "not-an-email",
                                  "password": "short",
                                  "displayName": "",
                                  "timezone": "UTC"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginReturnsGenericUnauthorizedForInvalidCredentials() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials."));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantSlug": "habitloop",
                                  "email": "person@example.com",
                                  "password": "wrong-password"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid credentials."));
    }
}
