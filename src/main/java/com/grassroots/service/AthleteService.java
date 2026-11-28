package com.grassroots.service;

import com.grassroots.ai.EmbeddingService;
import com.grassroots.dto.AthleteProfileRequest;
import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.PerformanceMetricRepository;
import com.grassroots.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;

import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AthleteService {

    private final AthleteRepository athleteRepository;
    private final UserRepository userRepository;
    private final PerformanceMetricRepository metricRepository;

    @Autowired(required = false)
    private EmbeddingService embeddingService;

    @Caching(evict = {
        @CacheEvict(value = "athleteProfiles", key = "#result.id"),
        @CacheEvict(value = "searchResults", allEntries = true)
    })
    public AthleteProfileResponse createOrUpdateProfile(AthleteProfileRequest request) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        Athlete athlete = athleteRepository.findByUserId(user.getId())
                .orElse(Athlete.builder().user(user).build());

        athlete.setSport(request.getSport());
        athlete.setAgeGroup(request.getAgeGroup());
        athlete.setPosition(request.getPosition());
        athlete.setExperience(request.getExperience());
        athlete.setPreferredStyle(request.getPreferredStyle());
        athlete.setAchievements(request.getAchievements());
        athlete.setCoverImageUrl(request.getCoverImageUrl());
        athlete.setCity(request.getCity());
        athlete.setState(request.getState());
        athlete.setBio(request.getBio());
        athlete.setVideoUrl(request.getVideoUrl());
        athlete.setPhotoUrl(request.getPhotoUrl());
        athlete.setLatitude(request.getLatitude());
        athlete.setLongitude(request.getLongitude());

        Athlete savedAthlete = athleteRepository.save(athlete);

        // Sync embedding vector when profile is created/updated
        if (embeddingService != null) {
            embeddingService.indexAthlete(savedAthlete);
        }

        return toResponse(savedAthlete, true);
    }

    @Cacheable(value = "athleteProfiles", key = "#id")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public AthleteProfileResponse getAthleteById(Long id) {
        Athlete athlete = athleteRepository.findById(id)
                .orElseThrow(() -> new com.grassroots.exception.ResourceNotFoundException("Athlete profile not found with id: " + id));
        return toResponse(athlete, false);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public AthleteProfileResponse getCurrentAthleteProfile() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        Athlete athlete = athleteRepository.findByUserId(user.getId())
                .orElseThrow(() -> new com.grassroots.exception.ResourceNotFoundException("No profile found for current user"));

        return toResponse(athlete, true);
    }

    @Caching(evict = {
        @CacheEvict(value = "athleteProfiles", key = "#result.id"),
        @CacheEvict(value = "searchResults", allEntries = true)
    })
    public AthleteProfileResponse saveMetrics(java.util.List<AthleteProfileResponse.MetricDTO> metrics) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        Athlete athlete = athleteRepository.findByUserId(user.getId())
                .orElseThrow(() -> new com.grassroots.exception.ResourceNotFoundException("No profile found for current user"));

        if (metrics != null && !metrics.isEmpty()) {
            for (AthleteProfileResponse.MetricDTO dto : metrics) {
                if (dto.getType() != null && dto.getValue() != null) {
                    com.grassroots.entity.PerformanceMetric pm = com.grassroots.entity.PerformanceMetric.builder()
                            .athlete(athlete)
                            .metricType(dto.getType().toUpperCase())
                            .metricValue(dto.getValue())
                            .build();
                    metricRepository.save(pm);
                }
            }
        }

        if (embeddingService != null) {
            embeddingService.indexAthlete(athlete);
        }

        return toResponse(athlete, true);
    }

    private AthleteProfileResponse toResponse(Athlete athlete) {
        return toResponse(athlete, false);
    }

    private AthleteProfileResponse toResponse(Athlete athlete, boolean includePrivateInfo) {
        var metrics = metricRepository.findByAthleteOrderByTimestampDesc(athlete).stream()
                .map(m -> AthleteProfileResponse.MetricDTO.builder()
                        .type(m.getMetricType())
                        .value(m.getMetricValue())
                        .timestamp(m.getTimestamp())
                        .build())
                .collect(Collectors.toList());

        return AthleteProfileResponse.builder()
                .id(athlete.getId())
                .userId(athlete.getUser().getId())
                .name(athlete.getUser().getName())
                .username(athlete.getUser().getUsername())
                .email(includePrivateInfo ? athlete.getUser().getEmail() : null)
                .sport(athlete.getSport())
                .ageGroup(athlete.getAgeGroup())
                .position(athlete.getPosition())
                .experience(athlete.getExperience())
                .preferredStyle(athlete.getPreferredStyle())
                .achievements(athlete.getAchievements())
                .coverImageUrl(athlete.getCoverImageUrl())
                .city(athlete.getCity())
                .state(athlete.getState())
                .bio(athlete.getBio())
                .videoUrl(athlete.getVideoUrl())
                .photoUrl(athlete.getPhotoUrl())
                .latitude(athlete.getLatitude())
                .longitude(athlete.getLongitude())
                .metrics(metrics)
                .createdAt(athlete.getCreatedAt())
                .build();
    }
}

