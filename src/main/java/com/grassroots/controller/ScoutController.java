package com.grassroots.controller;

import com.grassroots.dto.ScoutProfileRequest;
import com.grassroots.dto.ScoutProfileResponse;
import com.grassroots.service.ScoutService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/scouts")
@RequiredArgsConstructor
public class ScoutController {

    private final ScoutService scoutService;

    @PostMapping("/profile")
    @PreAuthorize("hasRole('SCOUT')")
    public ResponseEntity<ScoutProfileResponse> createOrUpdateProfile(
            @Valid @RequestBody ScoutProfileRequest request) {
        return ResponseEntity.ok(scoutService.createOrUpdateProfile(request));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('SCOUT')")
    public ResponseEntity<ScoutProfileResponse> getCurrentProfile() {
        return ResponseEntity.ok(scoutService.getCurrentScoutProfile());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ScoutProfileResponse> getScoutById(@PathVariable Long id) {
        return ResponseEntity.ok(scoutService.getScoutById(id));
    }
}
