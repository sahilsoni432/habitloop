package com.habitloop.common.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

public class TenantContext {

    public UUID tenantId() {
        Object tenantId = jwt().getClaims().get("tenant_id");
        if (tenantId == null) {
            throw new IllegalStateException("The authenticated token has no tenant_id claim.");
        }
        try {
            return UUID.fromString(tenantId.toString());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("The authenticated token has an invalid tenant_id claim.", exception);
        }
    }

    public String userId() {
        String subject = jwt().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new IllegalStateException("The authenticated token has no subject claim.");
        }
        return subject;
    }

    private Jwt jwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new IllegalStateException("An authenticated JWT is required.");
        }
        return jwt;
    }
}
