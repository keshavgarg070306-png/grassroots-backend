package com.grassroots.dto;

import com.grassroots.entity.PipelineStage;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Represents a single stage-transition audit record for a pipeline entry.
 * fromStage is null when the entry was first created (initial placement).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StageHistoryResponse {

    private Long id;
    private Long pipelineEntryId;
    private PipelineStage fromStage;    // null on initial entry creation
    private PipelineStage toStage;
    private Long movedByUserId;
    private String movedByUserName;
    private String reason;
    private LocalDateTime createdAt;
}
