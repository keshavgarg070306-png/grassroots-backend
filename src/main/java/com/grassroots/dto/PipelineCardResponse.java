package com.grassroots.dto;

import com.grassroots.entity.PipelineStage;
import com.grassroots.entity.TrialStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * Lightweight Kanban card DTO used in the grouped pipeline view.
 * Identical to PipelineEntryResponse — kept as a separate type so it can
 * diverge (e.g. add drag-and-drop ordering) without touching the list DTO.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PipelineCardResponse {

    private Long id;

    // Scout info
    private Long scoutId;

    // Athlete info (for Kanban card rendering)
    private Long athleteId;
    private String athleteName;
    private String sport;
    private String city;
    private String photoUrl;

    // Pipeline state
    private PipelineStage currentStage;
    private String notes;

    // Latest trial status linked to this entry (null if no trial)
    private TrialStatus latestTrialStatus;

    // Valid next stages — lets the frontend render drop targets without extra calls
    private Set<PipelineStage> validNextStages;

    private LocalDateTime updatedAt;
}
