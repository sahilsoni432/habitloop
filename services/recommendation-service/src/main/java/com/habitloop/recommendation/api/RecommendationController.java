package com.habitloop.recommendation.api;

import java.util.List;
import java.util.UUID;

import com.habitloop.common.security.TenantContext;
import com.habitloop.recommendation.application.RecommendationResponse;
import com.habitloop.recommendation.application.RecommendationService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {

    private final TenantContext tenantContext;
    private final RecommendationService recommendationService;

    public RecommendationController(TenantContext tenantContext, RecommendationService recommendationService) {
        this.tenantContext = tenantContext;
        this.recommendationService = recommendationService;
    }

    @Operation(summary = "Generate rule-based recommendations from activity and analytics data")
    @PostMapping("/refresh")
    public List<RecommendationResponse> refresh(@AuthenticationPrincipal Jwt jwt) {
        return recommendationService.refresh(tenantId(), userId(), jwt.getTokenValue());
    }

    @Operation(summary = "List recommendations for the authenticated user")
    @GetMapping
    public List<RecommendationResponse> list() {
        return recommendationService.list(tenantId(), userId());
    }

    @Operation(summary = "Accept a recommendation and apply its activity schedule")
    @PostMapping("/{id}/accept")
    public RecommendationResponse accept(
            @PathVariable("id") String id, @AuthenticationPrincipal Jwt jwt) {
        return recommendationService.accept(tenantId(), userId(), id, jwt.getTokenValue());
    }

    @Operation(summary = "Dismiss a recommendation")
    @PostMapping("/{id}/dismiss")
    public RecommendationResponse dismiss(@PathVariable("id") String id) {
        return recommendationService.dismiss(tenantId(), userId(), id);
    }

    private UUID tenantId() {
        return tenantContext.tenantId();
    }

    private UUID userId() {
        try {
            return UUID.fromString(tenantContext.userId());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is invalid.");
        }
    }
}
