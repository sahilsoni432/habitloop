package com.habitloop.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "HABITLOOP_JWT_SECRET=01234567890123456789012345678901")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class UserServiceApplicationIT {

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
    private ObjectMapper objectMapper;

    @Test
    void signupLoginAndTenantScopedProfileFlow() throws Exception {
        String unique = java.util.UUID.randomUUID().toString().replace("-", "");
        String tenantSlug = "test-" + unique;
        String email = unique + "@example.com";

        MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantSlug": "%s",
                                  "tenantName": "Integration Tenant",
                                  "email": "%s",
                                  "password": "password123",
                                  "displayName": "Integration User",
                                  "timezone": "UTC"
                                }
                                """.formatted(tenantSlug, email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andReturn();
        String signupToken = accessToken(signupResult);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantSlug": "%s",
                                  "email": "%s",
                                  "password": "password123"
                                }
                                """.formatted(tenantSlug, email)))
                .andExpect(status().isOk())
                .andReturn();
        String loginToken = accessToken(loginResult);

        MvcResult profileResult = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + loginToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.displayName").value("Integration User"))
                .andReturn();
        JsonNode profile = objectMapper.readTree(profileResult.getResponse().getContentAsString());
        String tenantId = profile.path("tenantId").asText();
        org.assertj.core.api.Assertions.assertThat(profile.path("id").asText()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(tenantId).isNotBlank();

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + signupToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "Updated Integration User",
                                  "timezone": "America/New_York"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenantId))
                .andExpect(jsonPath("$.displayName").value("Updated Integration User"))
                .andExpect(jsonPath("$.timezone").value("America/New_York"));

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + signupToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenantId))
                .andExpect(jsonPath("$.displayName").value("Updated Integration User"));
    }

    private String accessToken(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("accessToken")
                .asText();
    }
}
