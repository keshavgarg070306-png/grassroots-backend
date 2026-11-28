package com.grassroots.controller;

import com.grassroots.dto.ConnectionResponse;
import com.grassroots.dto.CreateConnectionRequest;
import com.grassroots.entity.User;
import com.grassroots.service.ConnectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/connections")
@RequiredArgsConstructor
@Tag(name = "Connections", description = "Scout-Athlete connection management")
@SecurityRequirement(name = "bearerAuth")
public class ConnectionController {

    private final ConnectionService connectionService;

    @PostMapping("/request/{athleteUserId}")
    @PreAuthorize("hasAnyRole('SCOUT', 'ADMIN')")
    @Operation(summary = "Send a professional connection request to an athlete")
    public ResponseEntity<ConnectionResponse> sendRequest(
            @PathVariable Long athleteUserId,
            @RequestBody(required = false) @Valid CreateConnectionRequest request,
            @AuthenticationPrincipal User scoutUser
    ) {
        String notes = (request != null) ? request.getNotes() : null;
        return ResponseEntity.ok(connectionService.sendRequest(athleteUserId, notes, scoutUser));
    }

    @PutMapping("/{connectionId}/respond")
    @PreAuthorize("hasAnyRole('ATHLETE', 'ADMIN')")
    @Operation(summary = "Athlete accepts or rejects a scout connection request")
    public ResponseEntity<ConnectionResponse> respondToRequest(
            @PathVariable Long connectionId,
            @RequestParam String action,
            @AuthenticationPrincipal User athleteUser
    ) {
        return ResponseEntity.ok(connectionService.respondToRequest(connectionId, action, athleteUser));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get current user's sent or received connections")
    public ResponseEntity<List<ConnectionResponse>> getMyConnections(
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(connectionService.getMyConnections(currentUser, status));
    }

    @GetMapping("/user/{userId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Check connection status between current user and target user")
    public ResponseEntity<ConnectionResponse> getConnectionWithUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal User currentUser
    ) {
        ConnectionResponse res = connectionService.getConnectionWithUser(userId, currentUser);
        if (res == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(res);
    }
}
