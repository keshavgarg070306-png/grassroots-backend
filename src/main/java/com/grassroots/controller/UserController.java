package com.grassroots.controller;

import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.dto.PublicProfileResponse;
import com.grassroots.dto.ScoutProfileResponse;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.ScoutProfile;
import com.grassroots.entity.User;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.ScoutProfileRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.service.AthleteService;
import com.grassroots.service.ScoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final ScoutProfileRepository scoutProfileRepository;
    private final AthleteService athleteService;
    private final ScoutService scoutService;
    private final com.grassroots.service.FollowService followService;
    private final com.grassroots.repository.ReelRepository reelRepository;

    @GetMapping("/profile/{username}")
    public ResponseEntity<PublicProfileResponse> getPublicProfile(@PathVariable String username) {
        User user = userRepository.findByUsername(username.toLowerCase().trim())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + username));

        PublicProfileResponse.PublicProfileResponseBuilder builder = PublicProfileResponse.builder()
                .userId(user.getId())
                .name(user.getName())
                .username(user.getUsername())
                .role(user.getRole().name());

        long followersCount = followService.getFollowersCount(user.getId());
        long followingCount = followService.getFollowingCount(user.getId());
        User currentUser = getCurrentUser();
        boolean isFollowedByMe = currentUser != null && followService.isFollowing(currentUser.getId(), user.getId());

        if (user.getRole() == Role.ATHLETE) {
            Athlete athlete = athleteRepository.findByUserId(user.getId()).orElse(null);
            if (athlete != null) {
                AthleteProfileResponse profile = athleteService.getAthleteById(athlete.getId());
                profile.setFollowersCount(followersCount);
                profile.setFollowingCount(followingCount);
                profile.setFollowedByMe(isFollowedByMe);
                profile.setPostsCount(reelRepository.countByAthleteId(athlete.getId()));
                builder.athleteProfile(profile);
            }
        } else if (user.getRole() == Role.SCOUT) {
            ScoutProfile scout = scoutProfileRepository.findByUserId(user.getId()).orElse(null);
            if (scout != null) {
                ScoutProfileResponse profile = scoutService.toResponse(scout, false);
                profile.setFollowersCount(followersCount);
                profile.setFollowingCount(followingCount);
                profile.setFollowedByMe(isFollowedByMe);
                builder.scoutProfile(profile);
            } else {
                builder.scoutProfile(ScoutProfileResponse.builder()
                        .userId(user.getId())
                        .name(user.getName())
                        .username(user.getUsername())
                        .followersCount(followersCount)
                        .followingCount(followingCount)
                        .isFollowedByMe(isFollowedByMe)
                        .build());
            }
        }

        return ResponseEntity.ok(builder.build());
    }

    @PostMapping("/{userId}/follow")
    public ResponseEntity<Void> followUser(@PathVariable Long userId) {
        User currentUser = getCurrentUser();
        if (currentUser == null) return ResponseEntity.status(401).build();
        followService.follow(userId, currentUser);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{userId}/follow")
    public ResponseEntity<Void> unfollowUser(@PathVariable Long userId) {
        User currentUser = getCurrentUser();
        if (currentUser == null) return ResponseEntity.status(401).build();
        followService.unfollow(userId, currentUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{userId}/followers")
    public ResponseEntity<java.util.List<com.grassroots.dto.FollowUserDTO>> getFollowers(@PathVariable Long userId) {
        return ResponseEntity.ok(followService.getFollowers(userId));
    }

    @GetMapping("/{userId}/following")
    public ResponseEntity<java.util.List<com.grassroots.dto.FollowUserDTO>> getFollowing(@PathVariable Long userId) {
        return ResponseEntity.ok(followService.getFollowing(userId));
    }

    private User getCurrentUser() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).orElse(null);
    }
}
