package com.grassroots.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectionResponse {
    private Long id;
    private Long scoutId;
    private String scoutName;
    private String scoutUsername;
    private Long athleteId;
    private String athleteName;
    private String athleteUsername;
    private String status;
    private String notes;
    private Long conversationId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
