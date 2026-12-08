package com.grassroots.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReelResponse {
    private Long id;
    private Long athleteId;
    private Long athleteUserId;
    private String athleteName;
    private String athleteUsername;
    private String sport;
    private String city;
    private String state;
    private String location;
    private String photoUrl;
    private String videoUrl;
    private String mediaType;
    private String thumbnailUrl;
    private String description;
    private String aiMetadata;
    private Integer likesCount;
    private Integer commentsCount;
    private Integer sharesCount;
    private boolean isLikedByMe;
    private LocalDateTime createdAt;
}
