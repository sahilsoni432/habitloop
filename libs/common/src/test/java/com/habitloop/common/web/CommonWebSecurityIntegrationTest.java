package com.habitloop.common.web;

import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.common.idempotency.IdempotencyKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(
        classes = CommonWebSecurityIntegrationTest.TestApplication.class,
        properties = {
            "HABITLOOP_JWT_SECRET=01234567890123456789012345678901",
            "habitloop.security.public-paths=/test/public"
        })
@AutoConfigureMockMvc
class CommonWebSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void configureJwtDecoder() {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("valid-token")
                .header("alg", "HS256")
                .subject("test-user")
                .claim("tenant_id", UUID.randomUUID().toString())
                .issuedAt(now.minusSeconds(1))
                .expiresAt(now.plusSeconds(60))
                .build();
        when(jwtDecoder.decode("valid-token")).thenReturn(jwt);
    }

    @Test
    void missingTokenReturnsUnauthorizedWithCorrelationId() throws Exception {
        mockMvc.perform(get("/test/protected"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(CorrelationIdFilter.HEADER_NAME));
    }

    @Test
    void configuredPublicPathReturnsOkWithoutToken() throws Exception {
        mockMvc.perform(get("/test/public"))
                .andExpect(status().isOk())
                .andExpect(content().string("public"));
    }

    @Test
    void malformedJsonReturnsProblemDetail() throws Exception {
        mockMvc.perform(post("/test/json")
                        .header("Authorization", "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void invalidIdempotencyKeyReturnsProblemDetail() throws Exception {
        mockMvc.perform(post("/test/idempotency")
                        .header("Authorization", "Bearer valid-token")
                        .header("Idempotency-Key", "invalid key"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void accessDeniedExceptionIsHandledBySpringSecurity() throws Exception {
        mockMvc.perform(get("/test/forbidden").header("Authorization", "Bearer valid-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authenticationExceptionIsHandledBySpringSecurity() throws Exception {
        mockMvc.perform(get("/test/auth-failure").header("Authorization", "Bearer valid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unexpectedExceptionReturnsGenericProblemDetail() throws Exception {
        mockMvc.perform(get("/test/boom").header("Authorization", "Bearer valid-token"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(content().string(not(containsString("secret detail"))));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(TestController.class)
    static class TestApplication {
    }

    @RestController
    static class TestController {

        @GetMapping("/test/public")
        String publicPath() {
            return "public";
        }

        @GetMapping("/test/protected")
        String protectedPath() {
            return "protected";
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("secret detail");
        }

        @GetMapping("/test/forbidden")
        String forbidden() {
            throw new AccessDeniedException("forbidden");
        }

        @GetMapping("/test/auth-failure")
        String authenticationFailure() {
            throw new BadCredentialsException("unauthenticated");
        }

        @PostMapping("/test/json")
        void json(@RequestBody TestPayload payload) {
        }

        @PostMapping("/test/idempotency")
        String idempotency(@RequestHeader("Idempotency-Key") String key) {
            return IdempotencyKeys.validateHeader(key);
        }
    }

    record TestPayload(String value) {
    }
}
