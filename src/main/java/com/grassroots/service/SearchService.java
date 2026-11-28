package com.grassroots.service;

import com.grassroots.dto.AthleteSearchResponse;
import com.grassroots.dto.MapPinResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.repository.AthleteRepository;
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

    /**
     * Paginated search with optional sport / state / ageGroup filters.
     * Blank strings are treated the same as null (filter ignored).
     * Enforces page and size parameter validation and deterministic sorting.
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

        // Normalise blanks, "null", "all", "none" to null so the JPQL "IS NULL" check skips the filter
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

        // Deterministic sorting: newest first, secondary sort on primary key ID
        PageRequest pageable = PageRequest.of(page, size,
                Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        Page<AthleteSearchResponse> resultPage = athleteRepository
                .searchAthletes(sportParam, stateParam, ageGroupParam, pageable)
                .map(this::toSearchResponse);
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

    private AthleteSearchResponse toSearchResponse(Athlete a) {
        return AthleteSearchResponse.builder()
                .id(a.getId())
                .name(a.getUser().getName())
                .sport(a.getSport())
                .ageGroup(a.getAgeGroup())
                .city(a.getCity())
                .state(a.getState())
                .photoUrl(a.getPhotoUrl())
                .videoUrl(a.getVideoUrl())
                .latitude(a.getLatitude())
                .longitude(a.getLongitude())
                .build();
    }
}
