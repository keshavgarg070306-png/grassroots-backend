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

    @GetMapping("/profile/{username}")
    public ResponseEntity<PublicProfileResponse> getPublicProfile(@PathVariable String username) {
        User user = userRepository.findByUsername(username.toLowerCase().trim())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + username));

        PublicProfileResponse.PublicProfileResponseBuilder builder = PublicProfileResponse.builder()
                .userId(user.getId())
                .name(user.getName())
                .username(user.getUsername())
                .role(user.getRole().name());

        if (user.getRole() == Role.ATHLETE) {
            Athlete athlete = athleteRepository.findByUserId(user.getId()).orElse(null);
            if (athlete != null) {
                builder.athleteProfile(athleteService.getAthleteById(athlete.getId()));
            }
        } else if (user.getRole() == Role.SCOUT) {
            ScoutProfile scout = scoutProfileRepository.findByUserId(user.getId()).orElse(null);
            if (scout != null) {
                builder.scoutProfile(scoutService.toResponse(scout, false));
            } else {
                builder.scoutProfile(ScoutProfileResponse.builder()
                        .userId(user.getId())
                        .name(user.getName())
                        .username(user.getUsername())
                        .build());
            }
        }

        return ResponseEntity.ok(builder.build());
    }
}
