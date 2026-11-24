package com.habitloop.integration.api;

import com.habitloop.common.security.TenantContext;
import com.habitloop.integration.application.ConnectionResponse;
import com.habitloop.integration.application.CreateConnectionRequest;
import com.habitloop.integration.application.CreatedConnectionResponse;
import com.habitloop.integration.application.DeviceEventResponse;
import com.habitloop.integration.application.IngestionResult;
import com.habitloop.integration.application.IntegrationService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/integrations")
public class IntegrationController {

    private final TenantContext tenantContext;
    private final IntegrationService integrationService;

    public IntegrationController(TenantContext tenantContext, IntegrationService integrationService) {
        this.tenantContext = tenantContext;
        this.integrationService = integrationService;
    }

    @Operation(summary = "Create a provider connection and return its one-time ingest key")
    @PostMapping("/connections")
    public ResponseEntity<CreatedConnectionResponse> createConnection(
            @Valid @RequestBody CreateConnectionRequest request, @AuthenticationPrincipal Jwt jwt) {
        CreatedConnectionResponse connection = integrationService.createConnection(
                tenantId(), userId(), request, jwt.getTokenValue());
        return ResponseEntity.created(URI.create("/api/integrations/connections/" + connection.connection().id()))
                .body(connection);
    }

    @Operation(summary = "List the authenticated user's integration connections")
    @GetMapping("/connections")
    public List<ConnectionResponse> listConnections() {
        return integrationService.listConnections(tenantId(), userId());
    }

    @Operation(summary = "Revoke an integration connection")
    @DeleteMapping("/connections/{id}")
    public ResponseEntity<Void> revokeConnection(@PathVariable("id") UUID id) {
        integrationService.revokeConnection(tenantId(), userId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Create a synthetic demo event for a connection")
    @PostMapping("/connections/{id}/demo-event")
    public ResponseEntity<DeviceEventResponse> createDemoEvent(@PathVariable("id") UUID id) {
        IngestionResult result = integrationService.createDemoEvent(tenantId(), userId(), id);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.event());
    }

    @Operation(summary = "Ingest a provider event using the connection's ingest key")
    @PostMapping("/events/{connectionId}")
    public ResponseEntity<DeviceEventResponse> ingest(
            @PathVariable("connectionId") UUID connectionId,
            @RequestHeader(name = "X-Ingest-Key", required = false) String ingestKey,
            @RequestBody byte[] rawBody) {
        IngestionResult result = integrationService.ingest(connectionId, ingestKey, rawBody);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.event());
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
