package com.grassroots.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RescheduleTrialRequest {

    @NotNull(message = "Proposed reschedule time is required")
    @Future(message = "Proposed reschedule time must be in the future")
    private LocalDateTime proposedTime;

    @NotBlank(message = "Reason for reschedule is required")
    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;
}
