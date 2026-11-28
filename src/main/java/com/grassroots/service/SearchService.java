package com.grassroots.service;

import com.grassroots.dto.AthleteSearchResponse;
import com.grassroots.dto.MapPinResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.FollowRepository;
import com.grassroots.repository.ReelRepository;
import com.grassroots.repository.ShortlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.grassroots.dto.CustomPage;
import org.springframework.cache.annotation.Cacheable;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchService {

    private final AthleteRepository athleteRepository;
    private final FollowRepository followRepository;
    private final ReelRepository reelRepository;
    private final ShortlistRepository shortlistRepository;

    /**
     * Advanced talent discovery search with multi-field filtering (sport, position, state, city, ageGroup, query).
     */
    public CustomPage<AthleteSearchResponse> searchAthletes(
            String sport,
            String position,
            String state,
            String city,
            String ageGroup,
            String query,
            int page,
            int size,
            User currentUser) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be less than zero");
        }
        if (size <= 0 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }

        String sportParam = normalizeParam(sport);
        String positionParam = normalizeParam(position);
        String stateParam = normalizeParam(state);
        String cityParam = normalizeParam(city);
        String queryParam = normalizeParam(query);
        AgeGroup ageGroupParam = null;
        String normalizedAgeGroup = normalizeParam(ageGroup);
        if (normalizedAgeGroup != null) {
            try {
                ageGroupParam = AgeGroup.valueOf(normalizedAgeGroup.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Invalid ageGroup value: '" + ageGroup +
                                "'. Valid values: U16, U17, U19, U23, SENIOR");
            }
        }

        PageRequest pageable = PageRequest.of(page, size,
                Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        Page<AthleteSearchResponse> resultPage = athleteRepository
                .searchAthletesAdvanced(sportParam, positionParam, stateParam, cityParam, ageGroupParam, queryParam, pageable)
                .map(a -> toSearchResponse(a, currentUser));
        return new CustomPage<>(resultPage.getContent(), resultPage.getPageable(), resultPage.getTotalElements());
    }

    /**
     * Paginated search with optional sport / state / ageGroup filters.
     * Maintained for backward compatibility.
     */
    @Cacheable(value = "searchResults")
    public CustomPage<AthleteSearchResponse> searchAthletes(
            String sport,
            String state,
            String ageGroup,
            int page,
            int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be less than zero");
        }
        if (size <= 0 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }

        String sportParam = normalizeParam(sport);
        String stateParam = normalizeParam(state);
        AgeGroup ageGroupParam = null;
        String normalizedAgeGroup = normalizeParam(ageGroup);
        if (normalizedAgeGroup != null) {
            try {
                ageGroupParam = AgeGroup.valueOf(normalizedAgeGroup.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Invalid ageGroup value: '" + ageGroup +
                                "'. Valid values: U16, U17, U19, U23, SENIOR");
            }
        }

        PageRequest pageable = PageRequest.of(page, size,
                Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        Page<AthleteSearchResponse> resultPage = athleteRepository
                .searchAthletes(sportParam, stateParam, ageGroupParam, pageable)
                .map(a -> toSearchResponse(a, null));
        return new CustomPage<>(resultPage.getContent(), resultPage.getPageable(), resultPage.getTotalElements());
    }

    /**
     * Returns athletes with geo-coordinates for map pin rendering.
     * Uses optimized DTO projection without full entity or collection loading.
     */
    public List<MapPinResponse> getMapPins() {
        return getMapPins(null, null, null, null);
    }

    /**
     * Viewport-aware bounding box query for map pin rendering.
     */
    public List<MapPinResponse> getMapPins(Double minLat, Double maxLat, Double minLng, Double maxLng) {
        return athleteRepository.findMapPins(minLat, maxLat, minLng, maxLng);
    }

    // Mappers

    private String normalizeParam(String param) {
        if (!StringUtils.hasText(param)) return null;
        String trimmed = param.trim();
        if (trimmed.equalsIgnoreCase("null") ||
                trimmed.equalsIgnoreCase("all") ||
                trimmed.equalsIgnoreCase("none") ||
                trimmed.equalsIgnoreCase("undefined") ||
                trimmed.equalsIgnoreCase("n/a")) {
            return null;
        }
        return trimmed;
    }

    private AthleteSearchResponse toSearchResponse(Athlete a, User currentUser) {
        long postsCount = 0;
        long followersCount = 0;
        boolean isFollowedByMe = false;
        boolean isShortlisted = false;

        try {
            if (reelRepository != null && a.getId() != null) {
                postsCount = reelRepository.countByAthleteId(a.getId());
            }
            if (followRepository != null && a.getUser() != null && a.getUser().getId() != null) {
                followersCount = followRepository.countByFollowingId(a.getUser().getId());
                if (currentUser != null) {
                    isFollowedByMe = followRepository.existsByFollowerIdAndFollowingId(currentUser.getId(), a.getUser().getId());
                }
            }
            if (shortlistRepository != null && currentUser != null && a.getId() != null) {
                isShortlisted = shortlistRepository.existsByScoutIdAndAthleteId(currentUser.getId(), a.getId());
            }
        } catch (Exception ignored) {}

        return AthleteSearchResponse.builder()
                .id(a.getId())
                .userId(a.getUser() != null ? a.getUser().getId() : null)
                .name(a.getUser() != null ? a.getUser().getName() : "")
                .username(a.getUser() != null ? a.getUser().getUsername() : null)
                .sport(a.getSport())
                .position(a.getPosition())
                .ageGroup(a.getAgeGroup())
                .city(a.getCity())
                .state(a.getState())
                .bio(a.getBio())
                .photoUrl(a.getPhotoUrl())
                .videoUrl(a.getVideoUrl())
                .latitude(a.getLatitude())
                .longitude(a.getLongitude())
                .postsCount(postsCount)
                .followersCount(followersCount)
                .isFollowedByMe(isFollowedByMe)
                .isShortlisted(isShortlisted)
                .build();
    }
}
