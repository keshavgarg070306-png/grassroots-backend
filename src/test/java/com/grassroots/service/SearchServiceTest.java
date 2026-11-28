package com.grassroots.service;

import com.grassroots.dto.AthleteSearchResponse;
import com.grassroots.dto.MapPinResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.FollowRepository;
import com.grassroots.repository.ReelRepository;
import com.grassroots.repository.ShortlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class SearchServiceTest {

    @Mock
    private AthleteRepository athleteRepository;

    @Mock
    private FollowRepository followRepository;

    @Mock
    private ReelRepository reelRepository;

    @Mock
    private ShortlistRepository shortlistRepository;

    @InjectMocks
    private SearchService searchService;

    private Athlete mockAthlete;

    @BeforeEach
    void setUp() {
        User athleteUser = User.builder()
                .id(1L)
                .name("Jane Athlete")
                .email("jane@example.com")
                .role(Role.ATHLETE)
                .build();

        mockAthlete = Athlete.builder()
                .id(100L)
                .user(athleteUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Chicago")
                .state("Illinois")
                .latitude(41.8781)
                .longitude(-87.6298)
                .build();
    }

    @Test
    void searchAthletes_HappyPath_ReturnsPaginatedResults() {
        Page<Athlete> page = new PageImpl<>(List.of(mockAthlete));
        when(athleteRepository.searchAthletes(eq("Football"), eq("Illinois"), eq(AgeGroup.U19), any(PageRequest.class)))
                .thenReturn(page);

        Page<AthleteSearchResponse> response = searchService.searchAthletes("Football", "Illinois", "U19", 0, 10);

        assertNotNull(response);
        assertEquals(1, response.getTotalElements());
        assertEquals("Jane Athlete", response.getContent().get(0).getName());
        assertEquals("Football", response.getContent().get(0).getSport());
    }

    @Test
    void searchAthletesAdvanced_HappyPath_ReturnsPaginatedResultsWithSocialStats() {
        Page<Athlete> page = new PageImpl<>(List.of(mockAthlete));
        when(athleteRepository.searchAthletesAdvanced(eq("Football"), eq("Striker"), eq("Illinois"), eq("Chicago"), eq(AgeGroup.U19), eq("Jane"), any(PageRequest.class)))
                .thenReturn(page);
        when(reelRepository.countByAthleteId(100L)).thenReturn(5L);
        when(followRepository.countByFollowingId(1L)).thenReturn(42L);

        Page<AthleteSearchResponse> response = searchService.searchAthletes("Football", "Striker", "Illinois", "Chicago", "U19", "Jane", 0, 10, null);

        assertNotNull(response);
        assertEquals(1, response.getTotalElements());
        assertEquals(5L, response.getContent().get(0).getPostsCount());
        assertEquals(42L, response.getContent().get(0).getFollowersCount());
    }

    @Test
    void searchAthletes_InvalidAgeGroup_ThrowsIllegalArgumentException() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                searchService.searchAthletes("Football", "Illinois", "INVALID_AGE_GROUP", 0, 10));

        assertTrue(exception.getMessage().contains("Invalid ageGroup value"));
        verify(athleteRepository, never()).searchAthletes(any(), any(), any(), any());
    }

    @Test
    void searchAthletes_EmptyFilters_NormalisesToNull() {
        Page<Athlete> page = new PageImpl<>(Collections.emptyList());
        when(athleteRepository.searchAthletes(isNull(), isNull(), isNull(), any(PageRequest.class)))
                .thenReturn(page);

        Page<AthleteSearchResponse> response = searchService.searchAthletes(" ", "", " ", 0, 10);

        assertNotNull(response);
        assertEquals(0, response.getTotalElements());
    }

    @Test
    void searchAthletes_NegativePage_ThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                searchService.searchAthletes("Football", "Illinois", "U19", -1, 10));
    }

    @Test
    void searchAthletes_InvalidSize_ThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                searchService.searchAthletes("Football", "Illinois", "U19", 0, 150));
    }

    @Test
    void getMapPins_HappyPath_ReturnsList() {
        MapPinResponse pin = MapPinResponse.builder()
                .id(100L)
                .name("Jane Athlete")
                .sport("Football")
                .city("Chicago")
                .latitude(41.8781)
                .longitude(-87.6298)
                .build();
        when(athleteRepository.findMapPins(null, null, null, null)).thenReturn(List.of(pin));

        List<MapPinResponse> pins = searchService.getMapPins();

        assertNotNull(pins);
        assertEquals(1, pins.size());
        assertEquals("Jane Athlete", pins.get(0).getName());
        assertEquals(41.8781, pins.get(0).getLatitude());
        assertEquals(-87.6298, pins.get(0).getLongitude());
    }

    @Test
    void getMapPins_WithBoundingBox_ReturnsFilteredPins() {
        MapPinResponse pin = MapPinResponse.builder()
                .id(100L)
                .name("Jane Athlete")
                .sport("Football")
                .city("Chicago")
                .latitude(41.8781)
                .longitude(-87.6298)
                .build();
        when(athleteRepository.findMapPins(40.0, 42.0, -88.0, -86.0)).thenReturn(List.of(pin));

        List<MapPinResponse> pins = searchService.getMapPins(40.0, 42.0, -88.0, -86.0);

        assertNotNull(pins);
        assertEquals(1, pins.size());
        verify(athleteRepository).findMapPins(40.0, 42.0, -88.0, -86.0);
    }
}
