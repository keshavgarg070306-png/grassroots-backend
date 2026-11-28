package com.grassroots.controller;

import com.grassroots.dto.AthleteSearchResponse;
import com.grassroots.dto.MapPinResponse;
import com.grassroots.service.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SCOUT')")
@Tag(name = "Search", description = "Athlete search and geospatial map queries")
@SecurityRequirement(name = "bearerAuth")
public class SearchController {

    private final SearchService searchService;

    /**
     * Paginated athlete search with optional filters.
     *
     * GET /api/search/athletes?sport=Football&state=Maharashtra&ageGroup=U19&page=0&size=12
     */
    @GetMapping("/athletes")
    @Operation(summary = "Search athletes by sport, state, and age group with validated pagination")
    public ResponseEntity<Page<AthleteSearchResponse>> searchAthletes(
            @RequestParam(required = false)               String sport,
            @RequestParam(required = false)               String state,
            @RequestParam(required = false)               String ageGroup,
            @RequestParam(defaultValue = "0")             int page,
            @RequestParam(defaultValue = "12")            int size
    ) {
        return ResponseEntity.ok(searchService.searchAthletes(sport, state, ageGroup, page, size));
    }

    /**
     * Athletes with coordinates for rendering map pins, with optional viewport bounding box.
     *
     * GET /api/search/athletes/map?minLat=...&maxLat=...&minLng=...&maxLng=...
     */
    @GetMapping("/athletes/map")
    @Operation(summary = "Get map pins with optional bounding box (minLat, maxLat, minLng, maxLng)")
    public ResponseEntity<List<MapPinResponse>> getMapPins(
            @RequestParam(required = false) Double minLat,
            @RequestParam(required = false) Double maxLat,
            @RequestParam(required = false) Double minLng,
            @RequestParam(required = false) Double maxLng
    ) {
        return ResponseEntity.ok(searchService.getMapPins(minLat, maxLat, minLng, maxLng));
    }
}
