package com.grassroots.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublicProfileResponse {
    private Long userId;
    private String name;
    private String username;
    private String role;
    private AthleteProfileResponse athleteProfile;
    private ScoutProfileResponse scoutProfile;
}
