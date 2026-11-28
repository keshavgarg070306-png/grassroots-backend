package com.grassroots.dto;

import com.grassroots.ai.ToolCallLogger;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CopilotResponse {

    /** The generated answer text. Null if an error occurred. */
    private String answer;

    /** List of tool calls made during this query for transparency. */
    private List<ToolCallLogger.ToolCallRecord> toolCalls;

    /** Sources used to generate the answer (tool names, vector search chunks). */
    private List<String> sources;

    /** Token usage statistics. */
    private TokenUsage tokenUsage;

    /** Estimated cost in USD for this request. */
    private Double estimatedCostUsd;

    /** Error message if the request failed. */
    private String error;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TokenUsage {
        private Long promptTokens;
        private Long completionTokens;
        private Long totalTokens;
    }
}
