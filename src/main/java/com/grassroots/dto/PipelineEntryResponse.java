package com.grassroots.dto;

import com.grassroots.entity.PipelineStage;
import com.grassroots.entity.TrialStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * Full representation of a scout's pipeline entry, returned after any write operation.
 * Also used for the paginated list endpoint. Contains enough data for a list view.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PipelineEntryResponse {

    private Long id;

    // Scout info
    private Long scoutId;
    private String scoutName;

    // Athlete info (basic)
    private Long athleteId;
    private String athleteName;
    private String athleteEmail;
    private String sport;
    private String city;
    private String state;
    private String photoUrl;

    // Pipeline state
    private PipelineStage currentStage;
    private String notes;

    // Latest trial status linked to this pipeline entry (null if no trial exists)
    private TrialStatus latestTrialStatus;

    // Valid next stages the scout may move to from currentStage
    private Set<PipelineStage> validNextStages;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
