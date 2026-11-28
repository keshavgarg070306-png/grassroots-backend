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
public class ScoutProfileResponse {
    private Long id;
    private Long userId;
    private String name;
    private String username;
    private String email;
    private String organization;
    private String specialization;
    private String location;
    private String experience;
    private String bio;
    private String contactPhone;
    private boolean phonePublic;
    private long followersCount;
    private long followingCount;
    private long connectionsCount;
    private boolean isFollowedByMe;
    private LocalDateTime createdAt;
}
