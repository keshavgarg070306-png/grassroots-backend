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
public class CommentDTO {
    private Long id;
    private Long postId;
    private Long userId;
    private String userName;
    private String userUsername;
    private String userRole;
    private String userPhotoUrl;
    private String content;
    private boolean isMyComment;
    private LocalDateTime createdAt;
}
