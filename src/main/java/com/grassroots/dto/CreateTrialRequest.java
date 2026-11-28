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
public class CreateTrialRequest {

    @NotNull(message = "Athlete ID is required")
    private Long athleteId;

    @NotNull(message = "Scheduled time is required")
    @Future(message = "Scheduled trial time must be in the future")
    private LocalDateTime scheduledTime;

    @NotBlank(message = "Trial location is required")
    @Size(max = 255, message = "Location cannot exceed 255 characters")
    private String location;

    private String notes;
}
