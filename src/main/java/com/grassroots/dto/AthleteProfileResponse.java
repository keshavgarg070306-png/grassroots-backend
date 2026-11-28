package com.grassroots.dto;

import com.grassroots.entity.AgeGroup;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AthleteProfileResponse {

    private Long id;

    // User info
    private Long userId;
    private String name;
    private String username;
    private String email;

    // Sports info
    private String sport;
    private AgeGroup ageGroup;
    private String position;
    private String experience;
    private String preferredStyle;
    private String achievements;
    private String coverImageUrl;

    // Location & Bio
    private String city;
    private String state;
    private String bio;
    private String videoUrl;
    private String photoUrl;
    private Double latitude;
    private Double longitude;

    // Social stats
    private long postsCount;
    private long followersCount;
    private long followingCount;
    private long connectionsCount;
    private boolean isFollowedByMe;
    private String connectionStatus; // NONE, PENDING, ACCEPTED, REJECTED

    // Performance Metrics
    private List<MetricDTO> metrics;

    private LocalDateTime createdAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MetricDTO {
        private String type;
        private Double value;
        private LocalDateTime timestamp;
    }
}
