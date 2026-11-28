package com.grassroots.controller;

import com.grassroots.ai.VideoAnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@Tag(name = "AI Video Analysis", description = "Sport-specific AI video biomechanical telemetry extraction")
@SecurityRequirement(name = "bearerAuth")
public class VideoAnalysisController {

    private final VideoAnalysisService videoAnalysisService;

    @PostMapping("/analyze-video")
    @PreAuthorize("hasRole('ATHLETE')")
    @Operation(summary = "Perform real AI video biomechanical analysis and calibrate sport-specific telemetry")
    public ResponseEntity<VideoAnalysisService.BiomechanicalResult> analyzeVideo(
            @RequestBody VideoAnalysisService.AnalysisRequest request
    ) {
        return ResponseEntity.ok(videoAnalysisService.analyzeVideo(request));
    }
}
