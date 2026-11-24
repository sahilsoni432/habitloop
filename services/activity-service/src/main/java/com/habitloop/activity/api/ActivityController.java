package com.habitloop.activity.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.habitloop.activity.application.ActivityLogResponse;
import com.habitloop.activity.application.ActivityLogResult;
import com.habitloop.activity.application.ActivityResponse;
import com.habitloop.activity.application.ActivityService;
import com.habitloop.activity.application.CreateActivityLogRequest;
import com.habitloop.activity.application.CreateActivityRequest;
import com.habitloop.activity.application.UpdateActivityRequest;
import com.habitloop.activity.application.UpdateScheduleRequest;
import com.habitloop.common.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/activities")
public class ActivityController {

    private final TenantContext tenantContext;
    private final ActivityService activityService;

    public ActivityController(TenantContext tenantContext, ActivityService activityService) {
        this.tenantContext = tenantContext;
        this.activityService = activityService;
    }

    @Operation(summary = "Create an activity")
    @PostMapping
    public ResponseEntity<ActivityResponse> create(@Valid @RequestBody CreateActivityRequest request) {
        ActivityResponse activity = activityService.create(tenantId(), userId(), request);
        return ResponseEntity.created(URI.create("/api/activities/" + activity.id())).body(activity);
    }

    @Operation(summary = "List the authenticated user's activities")
    @GetMapping
    public List<ActivityResponse> list() {
        return activityService.list(tenantId(), userId());
    }

    @Operation(summary = "Get an activity")
    @GetMapping("/{id}")
    public ActivityResponse get(@PathVariable("id") String id) {
        return activityService.get(tenantId(), userId(), id);
    }

    @Operation(summary = "Update an activity")
    @PutMapping("/{id}")
    public ActivityResponse update(
            @PathVariable("id") String id, @Valid @RequestBody UpdateActivityRequest request) {
        return activityService.update(tenantId(), userId(), id, request);
    }

    @Operation(summary = "Update an activity schedule")
    @PatchMapping("/{id}/schedule")
    public ActivityResponse updateSchedule(
            @PathVariable("id") String id, @Valid @RequestBody UpdateScheduleRequest request) {
        return activityService.updateSchedule(tenantId(), userId(), id, request);
    }

    @Operation(summary = "Soft-delete an activity while retaining its logs")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        activityService.delete(tenantId(), userId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Mark an activity as completed")
    @PostMapping("/{id}/complete")
    public ActivityResponse complete(@PathVariable("id") String id) {
        return activityService.complete(tenantId(), userId(), id);
    }

    @Operation(summary = "Create an activity log")
    @PostMapping("/{id}/logs")
    public ResponseEntity<ActivityLogResponse> createLog(
            @PathVariable("id") String id,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateActivityLogRequest request) {
        ActivityLogResult result =
                activityService.createLog(tenantId(), userId(), id, request, idempotencyKey);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.log());
    }

    @Operation(summary = "List an activity's logs")
    @GetMapping("/{id}/logs")
    public List<ActivityLogResponse> listLogs(@PathVariable("id") String id) {
        return activityService.listLogs(tenantId(), userId(), id);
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
