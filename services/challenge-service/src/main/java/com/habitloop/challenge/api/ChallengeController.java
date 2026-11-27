package com.habitloop.challenge.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.habitloop.challenge.application.ChallengeInviteResponse;
import com.habitloop.challenge.application.ChallengeParticipantResponse;
import com.habitloop.challenge.application.ChallengeResponse;
import com.habitloop.challenge.application.ChallengeService;
import com.habitloop.challenge.application.CreateChallengeRequest;
import com.habitloop.challenge.application.JoinChallengeRequest;
import com.habitloop.common.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/challenges")
public class ChallengeController {

    private final TenantContext tenantContext;
    private final ChallengeService challengeService;

    public ChallengeController(TenantContext tenantContext, ChallengeService challengeService) {
        this.tenantContext = tenantContext;
        this.challengeService = challengeService;
    }

    @Operation(summary = "Create a challenge and join it with an owned activity")
    @PostMapping
    public ResponseEntity<ChallengeResponse> create(
            @Valid @RequestBody CreateChallengeRequest request, @AuthenticationPrincipal Jwt jwt) {
        ChallengeResponse challenge =
                challengeService.create(tenantId(), userId(), request, jwt.getTokenValue());
        return ResponseEntity.created(URI.create("/api/challenges/" + challenge.id())).body(challenge);
    }

    @Operation(summary = "List challenges visible to the authenticated user")
    @GetMapping
    public List<ChallengeResponse> list() {
        return challengeService.list(tenantId(), userId());
    }

    @Operation(summary = "Get a visible challenge")
    @GetMapping("/{id}")
    public ChallengeResponse get(@PathVariable("id") String id) {
        return challengeService.get(tenantId(), userId(), id);
    }

    @Operation(summary = "Delete a challenge owned by the authenticated user")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        challengeService.delete(tenantId(), userId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Join a public challenge")
    @PostMapping("/{id}/join")
    public ResponseEntity<ChallengeParticipantResponse> join(
            @PathVariable("id") String id,
            @Valid @RequestBody JoinChallengeRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(challengeService.joinPublic(
                tenantId(), userId(), id, request, jwt.getTokenValue()));
    }

    @Operation(summary = "Create a seven-day invite for a challenge participant")
    @PostMapping("/{id}/invites")
    public ChallengeInviteResponse createInvite(@PathVariable("id") String id) {
        return challengeService.createInvite(tenantId(), userId(), id);
    }

    @Operation(summary = "Accept a challenge invite")
    @PostMapping("/invites/{code}/accept")
    public ResponseEntity<ChallengeParticipantResponse> acceptInvite(
            @PathVariable("code") String code,
            @Valid @RequestBody JoinChallengeRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(challengeService.acceptInvite(
                tenantId(), userId(), code, request, jwt.getTokenValue()));
    }

    @Operation(summary = "List participants in a visible challenge")
    @GetMapping("/{id}/participants")
    public List<ChallengeParticipantResponse> participants(@PathVariable("id") String id) {
        return challengeService.participants(tenantId(), userId(), id);
    }

    @Operation(summary = "Leave a challenge")
    @DeleteMapping("/{id}/participants/me")
    public ResponseEntity<Void> leave(@PathVariable("id") String id) {
        challengeService.leave(tenantId(), userId(), id);
        return ResponseEntity.noContent().build();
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
