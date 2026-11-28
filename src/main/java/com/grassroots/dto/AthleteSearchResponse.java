package com.grassroots.dto;

import com.grassroots.entity.AgeGroup;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AthleteSearchResponse {
    private Long id;
    private Long userId;
    private String name;
    private String username;
    private String sport;
    private String position;
    private AgeGroup ageGroup;
    private String city;
    private String state;
    private String bio;
    private String photoUrl;
    private String videoUrl;
    private Double latitude;
    private Double longitude;
    private long postsCount;
    private long followersCount;
    private boolean isFollowedByMe;
    private boolean isShortlisted;
}
