package com.grassroots.controller;

import com.grassroots.dto.*;
import com.grassroots.entity.TrialStatus;
import com.grassroots.service.TrialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/trials")
@RequiredArgsConstructor
@Tag(name = "Trials", description = "Physical recruitment trial scheduling and response management")
@SecurityRequirement(name = "bearerAuth")
public class TrialController {

    private final TrialService trialService;

    // --- Scout Endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('SCOUT')")
    @Operation(summary = "Schedule a new physical trial invitation with an athlete")
    public ResponseEntity<TrialResponse> createTrial(@Valid @RequestBody CreateTrialRequest request) {
        TrialResponse response = trialService.createTrial(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/scout")
    @PreAuthorize("hasRole('SCOUT')")
    @Operation(summary = "Get all trials created by the current scout with optional status filter")
    public ResponseEntity<List<TrialResponse>> getMyScoutTrials(@RequestParam(required = false) TrialStatus status) {
        return ResponseEntity.ok(trialService.getMyScoutTrials(status));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('SCOUT')")
    @Operation(summary = "Cancel an active trial")
    public ResponseEntity<TrialResponse> cancelTrial(
            @PathVariable Long id,
            @RequestBody(required = false) CancelTrialRequest request
    ) {
        return ResponseEntity.ok(trialService.cancelTrial(id, request));
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasRole('SCOUT')")
    @Operation(summary = "Mark an accepted trial as completed and advance the athlete in the pipeline")
    public ResponseEntity<TrialResponse> completeTrial(@PathVariable Long id) {
        return ResponseEntity.ok(trialService.completeTrial(id));
    }

    @PatchMapping("/{id}/reschedule/approve")
    @PreAuthorize("hasRole('SCOUT')")
    @Operation(summary = "Approve an athlete's proposed reschedule date and accept the trial")
    public ResponseEntity<TrialResponse> approveReschedule(@PathVariable Long id) {
        return ResponseEntity.ok(trialService.approveReschedule(id));
    }

    @PatchMapping("/{id}/reschedule/reject")
    @PreAuthorize("hasRole('SCOUT')")
    @Operation(summary = "Reject an athlete's proposed reschedule date and decline the trial")
    public ResponseEntity<TrialResponse> rejectReschedule(
            @PathVariable Long id,
            @RequestBody(required = false) RejectRescheduleRequest request
    ) {
        return ResponseEntity.ok(trialService.rejectReschedule(id, request));
    }

    // --- Athlete Endpoints ---

    @GetMapping("/athlete")
    @PreAuthorize("hasRole('ATHLETE')")
    @Operation(summary = "Get all trial invitations received by the current athlete with optional status filter")
    public ResponseEntity<List<TrialResponse>> getMyAthleteTrials(@RequestParam(required = false) TrialStatus status) {
        return ResponseEntity.ok(trialService.getMyAthleteTrials(status));
    }

    @PatchMapping("/{id}/accept")
    @PreAuthorize("hasRole('ATHLETE')")
    @Operation(summary = "Accept a pending trial invitation")
    public ResponseEntity<TrialResponse> acceptTrial(@PathVariable Long id) {
        return ResponseEntity.ok(trialService.acceptTrial(id));
    }

    @PatchMapping("/{id}/decline")
    @PreAuthorize("hasRole('ATHLETE')")
    @Operation(summary = "Decline a pending trial invitation")
    public ResponseEntity<TrialResponse> declineTrial(
            @PathVariable Long id,
            @RequestBody(required = false) DeclineTrialRequest request
    ) {
        return ResponseEntity.ok(trialService.declineTrial(id, request));
    }

    @PatchMapping("/{id}/reschedule")
    @PreAuthorize("hasRole('ATHLETE')")
    @Operation(summary = "Request a reschedule for a pending trial invitation with proposed date and reason")
    public ResponseEntity<TrialResponse> requestReschedule(
            @PathVariable Long id,
            @Valid @RequestBody RescheduleTrialRequest request
    ) {
        return ResponseEntity.ok(trialService.requestReschedule(id, request));
    }
}
