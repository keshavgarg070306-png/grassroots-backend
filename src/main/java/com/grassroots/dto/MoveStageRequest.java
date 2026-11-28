package com.grassroots.dto;

import com.grassroots.entity.PipelineStage;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request body for a scout manually moving a pipeline entry to another stage.
 * Transition rules from PipelineTransitionService are enforced server-side — the controller
 * never validates stage logic.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MoveStageRequest {

    @NotNull(message = "New pipeline stage is required")
    private PipelineStage newStage;

    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;
}
