package com.habitloop.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class TenantContextTest {

    private final TenantContext tenantContext = new TenantContext();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void readsTenantAndUserFromAuthenticatedJwt() {
        UUID tenantId = UUID.randomUUID();
        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "user-123", "tenant_id", tenantId.toString()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, "token"));

        assertThat(tenantContext.tenantId()).isEqualTo(tenantId);
        assertThat(tenantContext.userId()).isEqualTo("user-123");
    }

    @Test
    void rejectsMissingJwtAuthentication() {
        assertThatThrownBy(tenantContext::tenantId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("authenticated JWT");
    }

    @Test
    void rejectsInvalidTenantClaim() {
        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "user-123", "tenant_id", "not-a-uuid"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, "token"));

        assertThatThrownBy(tenantContext::tenantId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid tenant_id");
    }
}
