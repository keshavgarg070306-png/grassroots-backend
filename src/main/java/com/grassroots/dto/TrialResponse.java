package com.grassroots.dto;

import com.grassroots.entity.TrialStatus;
import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrialResponse {

    private Long id;
    private Long scoutId;
    private String scoutName;
    private String scoutEmail;
    private Long athleteId;
    private String athleteName;
    private String sport;
    private Long pipelineEntryId;
    private LocalDateTime scheduledTime;
    private String location;
    private TrialStatus status;
    private String notes;
    private LocalDateTime rescheduledTime;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
