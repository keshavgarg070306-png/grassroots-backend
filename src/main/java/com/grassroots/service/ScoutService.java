package com.grassroots.service;

import com.grassroots.dto.ScoutProfileRequest;
import com.grassroots.dto.ScoutProfileResponse;
import com.grassroots.entity.ScoutProfile;
import com.grassroots.entity.User;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.ScoutProfileRepository;
import com.grassroots.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ScoutService {

    private final ScoutProfileRepository scoutProfileRepository;
    private final UserRepository userRepository;

    public ScoutProfileResponse createOrUpdateProfile(ScoutProfileRequest request) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        ScoutProfile profile = scoutProfileRepository.findByUser(user)
                .orElse(ScoutProfile.builder().user(user).build());

        profile.setOrganization(request.getOrganization());
        profile.setSpecialization(request.getSpecialization());
        profile.setLocation(request.getLocation());
        profile.setExperience(request.getExperience());
        profile.setBio(request.getBio());
        profile.setContactPhone(request.getContactPhone());
        profile.setPhonePublic(request.isPhonePublic());

        ScoutProfile saved = scoutProfileRepository.save(profile);
        return toResponse(saved, true);
    }

    @Transactional(readOnly = true)
    public ScoutProfileResponse getCurrentScoutProfile() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        ScoutProfile profile = scoutProfileRepository.findByUser(user)
                .orElseGet(() -> ScoutProfile.builder().user(user).build());

        return toResponse(profile, true);
    }

    @Transactional(readOnly = true)
    public ScoutProfileResponse getScoutById(Long id) {
        ScoutProfile profile = scoutProfileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Scout profile not found with id: " + id));
        return toResponse(profile, false);
    }

    public ScoutProfileResponse toResponse(ScoutProfile profile, boolean isOwner) {
        User u = profile.getUser();
        return ScoutProfileResponse.builder()
                .id(profile.getId())
                .userId(u != null ? u.getId() : null)
                .name(u != null ? u.getName() : null)
                .username(u != null ? u.getUsername() : null)
                .email(isOwner && u != null ? u.getEmail() : null)
                .organization(profile.getOrganization())
                .specialization(profile.getSpecialization())
                .location(profile.getLocation())
                .experience(profile.getExperience())
                .bio(profile.getBio())
                .contactPhone((isOwner || profile.isPhonePublic()) ? profile.getContactPhone() : null)
                .phonePublic(profile.isPhonePublic())
                .createdAt(profile.getCreatedAt())
                .build();
    }
}
