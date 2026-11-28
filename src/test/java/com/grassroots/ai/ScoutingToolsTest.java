package com.grassroots.ai;

import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.dto.AthleteSearchResponse;
import com.grassroots.dto.CustomPage;
import com.grassroots.dto.ShortlistResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.repository.ShortlistRepository;
import com.grassroots.service.AthleteService;
import com.grassroots.service.SearchService;
import com.grassroots.service.ShortlistService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScoutingToolsTest {

    @Mock
    private SearchService searchService;

    @Mock
    private AthleteService athleteService;

    @Mock
    private ShortlistRepository shortlistRepository;

    @Mock
    private ShortlistService shortlistService;

    private ToolCallLogger logger;
    private ScoutingTools tools;

    @BeforeEach
    void setUp() {
        logger = new ToolCallLogger();
        tools = new ScoutingTools(
                searchService, athleteService, shortlistRepository,
                shortlistService, 100L, logger);
    }

    @Test
    void testSearchAthletes_Success() {
        var athlete = AthleteSearchResponse.builder()
                .id(1L)
                .name("Ranjit Bajaj")
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Chandigarh")
                .state("Punjab")
                .build();

        when(searchService.searchAthletes(eq("Football"), eq("Punjab"), eq("U19"), anyInt(), anyInt()))
                .thenReturn(new CustomPage<>(List.of(athlete)));

        String result = tools.searchAthletes("Football", "Punjab", "U19");

        assertNotNull(result);
        assertTrue(result.contains("Ranjit Bajaj"));
        assertTrue(result.contains("Football"));
        assertEquals(1, logger.getRecords().size());
        assertEquals("searchAthletes", logger.getRecords().get(0).getToolName());
    }

    @Test
    void testSearchAthletes_NoResults() {
        when(searchService.searchAthletes(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new CustomPage<>(Collections.emptyList()));

        String result = tools.searchAthletes("Cricket", "Goa", null);

        assertTrue(result.contains("No athletes found"));
        assertEquals(1, logger.getRecords().size());
    }

    @Test
    void testGetAthleteProfile_Success() {
        var profile = AthleteProfileResponse.builder()
                .id(1L)
                .name("Ranjit Bajaj")
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Chandigarh")
                .state("Punjab")
                .bio("Top forward")
                .metrics(List.of(
                        AthleteProfileResponse.MetricDTO.builder()
                                .type("SPEED")
                                .value(94.2)
                                .build()
                ))
                .build();

        when(athleteService.getAthleteById(1L)).thenReturn(profile);

        String result = tools.getAthleteProfile(1L);

        assertTrue(result.contains("Ranjit Bajaj"));
        assertTrue(result.contains("SPEED: 94.2"));
        assertEquals(1, logger.getRecords().size());
    }

    @Test
    void testGetAthleteProfile_NotFound() {
        when(athleteService.getAthleteById(999L)).thenThrow(new RuntimeException("Not found"));

        String result = tools.getAthleteProfile(999L);

        assertTrue(result.contains("Athlete not found with ID: 999"));
    }

    @Test
    void testGetShortlistStatus_AlreadyShortlisted() {
        when(shortlistRepository.existsByScoutIdAndAthleteId(100L, 1L)).thenReturn(true);

        String result = tools.getShortlistStatus(1L);

        assertTrue(result.contains("ALREADY on your shortlist"));
    }

    @Test
    void testGetShortlistStatus_NotShortlisted() {
        when(shortlistRepository.existsByScoutIdAndAthleteId(100L, 2L)).thenReturn(false);

        String result = tools.getShortlistStatus(2L);

        assertTrue(result.contains("NOT on your shortlist"));
    }

    @Test
    void testGetMyShortlist_Populated() {
        var item = ShortlistResponse.builder()
                .athleteId(1L)
                .athleteName("Ranjit Bajaj")
                .sport("Football")
                .city("Chandigarh")
                .state("Punjab")
                .build();

        when(shortlistService.getMyShortlist()).thenReturn(List.of(item));

        String result = tools.getMyShortlist();

        assertTrue(result.contains("Ranjit Bajaj"));
        assertTrue(result.contains("1 athletes"));
    }

    @Test
    void testGetMyShortlist_Empty() {
        when(shortlistService.getMyShortlist()).thenReturn(Collections.emptyList());

        String result = tools.getMyShortlist();

        assertTrue(result.contains("Your shortlist is empty"));
    }
}
