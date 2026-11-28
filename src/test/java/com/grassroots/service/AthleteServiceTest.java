package com.grassroots.service;

import com.grassroots.dto.AthleteProfileRequest;
import com.grassroots.dto.AthleteProfileResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.PerformanceMetricRepository;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AthleteServiceTest {

    @Mock
    private AthleteRepository athleteRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PerformanceMetricRepository metricRepository;

    @InjectMocks
    private AthleteService athleteService;

    private User mockUser;
    private Athlete mockAthlete;
    private AthleteProfileRequest request;

    @BeforeEach
    void setUp() {
        mockUser = User.builder()
                .id(1L)
                .name("Jane Athlete")
                .email("jane@example.com")
                .role(Role.ATHLETE)
                .build();

        mockAthlete = Athlete.builder()
                .id(100L)
                .user(mockUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Chicago")
                .state("Illinois")
                .bio("Top goalkeeper")
                .build();

        request = new AthleteProfileRequest();
        request.setSport("Football");
        request.setAgeGroup(AgeGroup.U19);
        request.setCity("Chicago");
        request.setState("Illinois");
        request.setBio("Top goalkeeper");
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
    void createOrUpdateProfile_HappyPath_CreatesNewProfile() {
        mockAuthentication("jane@example.com");
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(mockUser));
        when(athleteRepository.findByUserId(1L)).thenReturn(Optional.empty()); // simulate new profile
        when(athleteRepository.save(any(Athlete.class))).thenReturn(mockAthlete);
        when(metricRepository.findByAthleteOrderByTimestampDesc(any(Athlete.class)))
                .thenReturn(Collections.emptyList());

        AthleteProfileResponse response = athleteService.createOrUpdateProfile(request);

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("Football", response.getSport());
        assertEquals(AgeGroup.U19, response.getAgeGroup());
        verify(athleteRepository).save(any(Athlete.class));
    }

    @Test
    void createOrUpdateProfile_UserNotFound_ThrowsUsernameNotFoundException() {
        mockAuthentication("unknown@example.com");
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> athleteService.createOrUpdateProfile(request));
        verify(athleteRepository, never()).save(any(Athlete.class));
    }

    @Test
    void getAthleteById_HappyPath_ReturnsProfile() {
        when(athleteRepository.findById(100L)).thenReturn(Optional.of(mockAthlete));
        when(metricRepository.findByAthleteOrderByTimestampDesc(mockAthlete)).thenReturn(Collections.emptyList());

        AthleteProfileResponse response = athleteService.getAthleteById(100L);

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("Jane Athlete", response.getName());
        assertNull(response.getEmail(), "Public profile must not expose athlete email");
    }

    @Test
    void getAthleteById_NotFound_ThrowsRuntimeException() {
        when(athleteRepository.findById(999L)).thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(RuntimeException.class, () -> athleteService.getAthleteById(999L));
        assertTrue(exception.getMessage().contains("Athlete profile not found"));
    }

    @Test
    void getCurrentAthleteProfile_HappyPath_ReturnsProfile() {
        mockAuthentication("jane@example.com");
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(mockUser));
        when(athleteRepository.findByUserId(1L)).thenReturn(Optional.of(mockAthlete));
        when(metricRepository.findByAthleteOrderByTimestampDesc(mockAthlete)).thenReturn(Collections.emptyList());

        AthleteProfileResponse response = athleteService.getCurrentAthleteProfile();

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("jane@example.com", response.getEmail());
    }

    @Test
    void getCurrentAthleteProfile_NoProfileExists_ThrowsRuntimeException() {
        mockAuthentication("jane@example.com");
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(mockUser));
        when(athleteRepository.findByUserId(1L)).thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(RuntimeException.class, () -> athleteService.getCurrentAthleteProfile());
        assertEquals("No profile found for current user", exception.getMessage());
    }
}
