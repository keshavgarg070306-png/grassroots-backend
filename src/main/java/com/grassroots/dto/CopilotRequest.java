package com.grassroots.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CopilotRequest {

    @NotBlank(message = "Query must not be blank")
    private String query;

    /**
     * Previous conversation turns for multi-turn context.
     * Each entry has a role ("user" or "assistant") and content.
     */
    private List<ConversationTurn> conversationHistory;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConversationTurn {
        private String role;    // "user" or "assistant"
        private String content;
    }
}
