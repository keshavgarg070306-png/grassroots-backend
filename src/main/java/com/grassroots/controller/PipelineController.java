package com.grassroots.controller;

import com.grassroots.dto.*;
import com.grassroots.entity.PipelineStage;
import com.grassroots.service.PipelineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST endpoints for a scout's talent pipeline (Kanban board operations).
 * All endpoints are restricted to ROLE_SCOUT at class level; ownership is
 * verified per-entry inside PipelineService — never solely in this controller.
 */
@RestController
@RequestMapping("/api/scout/pipeline")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SCOUT')")
@Tag(name = "Pipeline", description = "Scout talent pipeline management (Kanban stages)")
@SecurityRequirement(name = "bearerAuth")
public class PipelineController {

    private final PipelineService pipelineService;

    @PostMapping
    @Operation(summary = "Add an athlete to the scout's pipeline at stage SPOTTED")
    public ResponseEntity<PipelineEntryResponse> addToPipeline(
            @Valid @RequestBody AddToPipelineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pipelineService.addToPipeline(request));
    }

    @GetMapping
    @Operation(summary = "List the scout's pipeline entries (paginated, with optional sport/stage filters)")
    public ResponseEntity<Page<PipelineEntryResponse>> getMyPipeline(
            @RequestParam(required = false) PipelineStage stage,
            @RequestParam(required = false) String sport,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ResponseEntity.ok(pipelineService.getMyPipeline(stage, sport, pageable));
    }

    @GetMapping("/grouped")
    @Operation(summary = "Get the scout's full pipeline grouped by stage (Kanban board data source)")
    public ResponseEntity<Map<PipelineStage, List<PipelineCardResponse>>> getGroupedPipeline() {
        return ResponseEntity.ok(pipelineService.getGroupedPipeline());
    }

    @PatchMapping("/{id}/stage")
    @Operation(summary = "Move a pipeline entry to another stage (transition rules enforced server-side)")
    public ResponseEntity<PipelineEntryResponse> moveStage(
            @PathVariable Long id,
            @Valid @RequestBody MoveStageRequest request) {
        return ResponseEntity.ok(pipelineService.moveStage(id, request));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get the stage-transition audit history for a pipeline entry")
    public ResponseEntity<List<StageHistoryResponse>> getStageHistory(@PathVariable Long id) {
        return ResponseEntity.ok(pipelineService.getStageHistory(id));
    }

    @PatchMapping("/{id}/notes")
    @Operation(summary = "Add or replace the private note on a pipeline entry (scout-private)")
    public ResponseEntity<PipelineEntryResponse> updateNotes(
            @PathVariable Long id,
            @Valid @RequestBody UpdateNotesRequest request) {
        return ResponseEntity.ok(pipelineService.updateNotes(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove an athlete from the scout's pipeline")
    public ResponseEntity<Void> removePipelineEntry(@PathVariable Long id) {
        pipelineService.removePipelineEntry(id);
        return ResponseEntity.noContent().build();
    }
}
