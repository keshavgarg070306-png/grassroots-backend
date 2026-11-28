package com.grassroots.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request body for a scout adding an athlete to their recruitment pipeline.
 * The entry always starts at SPOTTED; scouts cannot directly create entries at later stages.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AddToPipelineRequest {

    @NotNull(message = "Athlete ID is required")
    private Long athleteId;

    @Size(max = 2000, message = "Notes cannot exceed 2000 characters")
    private String notes;
}
