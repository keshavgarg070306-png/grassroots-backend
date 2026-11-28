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
public class FollowUserDTO {
    private Long userId;
    private String name;
    private String username;
    private String role;
    private String photoUrl;
    private LocalDateTime followedAt;
}
