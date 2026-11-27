package com.habitloop.analytics.api;

import java.util.List;
import java.util.UUID;

import com.habitloop.analytics.application.AnalyticsQueryService;
import com.habitloop.analytics.application.AnalyticsResponses.ActivitySummary;
import com.habitloop.analytics.application.AnalyticsResponses.ActivityTiming;
import com.habitloop.analytics.application.AnalyticsResponses.ChallengeProgress;
import com.habitloop.analytics.application.AnalyticsResponses.DailyCount;
import com.habitloop.analytics.application.AnalyticsResponses.SignupCohort;
import com.habitloop.common.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Validated
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final TenantContext tenantContext;
    private final AnalyticsQueryService queryService;

    public AnalyticsController(TenantContext tenantContext, AnalyticsQueryService queryService) {
        this.tenantContext = tenantContext;
        this.queryService = queryService;
    }

    @Operation(summary = "Get completion, missed-day, and streak summaries for the authenticated user's activities")
    @GetMapping("/summary")
    public List<ActivitySummary> summary() {
        return queryService.summary(tenantId(), userId());
    }

    @Operation(summary = "Get daily activity counts over a date window of up to 90 days")
    @GetMapping("/trends")
    public List<DailyCount> trends(
            @RequestParam(name = "days", defaultValue = "30") @Min(1) @Max(90) int days,
            @RequestParam(name = "activityId", required = false) @Size(max = 100) List<UUID> activityIds) {
        return queryService.trends(tenantId(), userId(), days, activityIds);
    }

    @Operation(summary = "Get completion hours and timezone for one of the authenticated user's activities")
    @GetMapping("/activities/{id}/timing")
    public ActivityTiming timing(@PathVariable("id") UUID activityId) {
        return queryService.timing(tenantId(), userId(), activityId);
    }

    @Operation(summary = "Get challenge member completion days; the caller must be an active member")
    @GetMapping("/challenges/{id}/progress")
    public ChallengeProgress challengeProgress(@PathVariable("id") UUID challengeId) {
        return queryService.challengeProgress(tenantId(), userId(), challengeId);
    }

    @Operation(summary = "Get tenant signup-week cohorts and their active-in-last-seven-days percentage")
    @GetMapping("/cohorts")
    public List<SignupCohort> cohorts() {
        return queryService.cohorts(tenantId());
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
