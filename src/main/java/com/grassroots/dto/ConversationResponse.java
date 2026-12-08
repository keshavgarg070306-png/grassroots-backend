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
public class ConversationResponse {
    private Long id;
    private Long connectionId;
    private Long otherUserId;
    private String otherUserName;
    private String otherUserUsername;
    private String otherUserRole;
    private String otherUserPhoto;
    private String otherUserSubtitle;
    private String lastMessage;
    private LocalDateTime lastMessageTime;
    private long unreadCount;
    private LocalDateTime updatedAt;
}
