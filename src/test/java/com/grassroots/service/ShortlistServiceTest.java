package com.grassroots.service;

import com.grassroots.dto.ShortlistRequest;
import com.grassroots.dto.ShortlistResponse;
import com.grassroots.entity.*;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.ShortlistRepository;
import com.grassroots.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ShortlistServiceTest {

    @Mock
    private ShortlistRepository shortlistRepository;

    @Mock
    private AthleteRepository athleteRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private PdfGeneratorService pdfGeneratorService;

    @InjectMocks
    private ShortlistService shortlistService;

    private User scoutUser;
    private User athleteUser;
    private Athlete mockAthlete;
    private Shortlist shortlistEntry;
    private ShortlistRequest shortlistRequest;

    @BeforeEach
    void setUp() {
        scoutUser = User.builder()
                .id(2L)
                .name("Jose Scout")
                .email("scout@example.com")
                .role(Role.SCOUT)
                .build();

        athleteUser = User.builder()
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
                .build();

        shortlistEntry = Shortlist.builder()
                .id(500L)
                .scout(scoutUser)
                .athlete(mockAthlete)
                .note("Great keeper")
                .build();

        shortlistRequest = new ShortlistRequest();
        shortlistRequest.setNote("Great keeper");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void mockAuthentication(String email) {
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        SecurityContextHolder.setContext(securityContext);
    }

    @Test
    void addToShortlist_HappyPath_AddsAthleteAndSendsNotification() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(athleteRepository.findById(100L)).thenReturn(Optional.of(mockAthlete));
        when(shortlistRepository.existsByScoutIdAndAthleteId(scoutUser.getId(), mockAthlete.getId())).thenReturn(false);
        when(shortlistRepository.save(any(Shortlist.class))).thenReturn(shortlistEntry);

        ShortlistResponse response = shortlistService.addToShortlist(100L, shortlistRequest);

        assertNotNull(response);
        assertEquals(500L, response.getShortlistId());
        assertEquals("Great keeper", response.getNote());
        assertEquals("Jane Athlete", response.getAthleteName());
        verify(shortlistRepository).save(any(Shortlist.class));
        verify(notificationService).createNotificationRequired(
                eq(mockAthlete.getUser()),
                eq("New Scout Interest"),
                eq("A Senior Scout has added you to their Shortlist."),
                eq("SHORTLIST"),
                eq(500L));
    }

    @Test
    void addToShortlist_AlreadyInShortlist_ThrowsRuntimeException() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(athleteRepository.findById(100L)).thenReturn(Optional.of(mockAthlete));
        when(shortlistRepository.existsByScoutIdAndAthleteId(scoutUser.getId(), mockAthlete.getId())).thenReturn(true);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> shortlistService.addToShortlist(100L, shortlistRequest));

        assertEquals("Athlete is already in your shortlist", exception.getMessage());
        verify(shortlistRepository, never()).save(any(Shortlist.class));
    }

    @Test
    void addToShortlist_AthleteNotFound_ThrowsRuntimeException() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(athleteRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> shortlistService.addToShortlist(999L, shortlistRequest));
    }

    @Test
    void removeFromShortlist_HappyPath_DeletesEntry() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(shortlistRepository.existsByScoutIdAndAthleteId(scoutUser.getId(), 100L)).thenReturn(true);

        shortlistService.removeFromShortlist(100L);

        verify(shortlistRepository).deleteByScoutIdAndAthleteId(scoutUser.getId(), 100L);
    }

    @Test
    void removeFromShortlist_NotInShortlist_ThrowsRuntimeException() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(shortlistRepository.existsByScoutIdAndAthleteId(scoutUser.getId(), 100L)).thenReturn(false);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> shortlistService.removeFromShortlist(100L));

        assertEquals("Athlete is not in your shortlist", exception.getMessage());
        verify(shortlistRepository, never()).deleteByScoutIdAndAthleteId(anyLong(), anyLong());
    }

    @Test
    void getMyShortlist_HappyPath_ReturnsList() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(shortlistRepository.findByScoutId(scoutUser.getId())).thenReturn(List.of(shortlistEntry));

        List<ShortlistResponse> list = shortlistService.getMyShortlist();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("Jane Athlete", list.get(0).getAthleteName());
    }

    @Test
    void getScoutsWhoShortlistedMe_HappyPath_ReturnsScoutConnections() {
        mockAuthentication("jane@example.com");
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(athleteUser));
        when(athleteRepository.findByUserEmail("jane@example.com")).thenReturn(Optional.of(mockAthlete));
        when(shortlistRepository.findByAthleteId(mockAthlete.getId())).thenReturn(List.of(shortlistEntry));

        List<ShortlistResponse> list = shortlistService.getScoutsWhoShortlistedMe();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("Jose Scout", list.get(0).getScoutName());
        assertEquals("Jane Athlete", list.get(0).getAthleteName());
    }

    @Test
    void exportShortlistPdf_HappyPath_GeneratesPdfBytes() {
        mockAuthentication("scout@example.com");
        when(userRepository.findByEmail("scout@example.com")).thenReturn(Optional.of(scoutUser));
        when(shortlistRepository.findByScoutId(scoutUser.getId())).thenReturn(List.of(shortlistEntry));
        byte[] expectedPdf = new byte[] { 1, 2, 3 };
        when(pdfGeneratorService.generateShortlistPdf(eq("Jose Scout"), anyList())).thenReturn(expectedPdf);

        byte[] pdfBytes = shortlistService.exportShortlistPdf();

        assertArrayEquals(expectedPdf, pdfBytes);
    }
}
