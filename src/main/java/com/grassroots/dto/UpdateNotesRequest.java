package com.grassroots.dto;

import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request body for a scout updating the private notes on a pipeline entry.
 * Null or blank notes are allowed — scouts can clear their own notes at any time.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateNotesRequest {

    @Size(max = 2000, message = "Notes cannot exceed 2000 characters")
    private String notes;
}
