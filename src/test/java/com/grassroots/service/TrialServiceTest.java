package com.grassroots.service;

import com.grassroots.dto.*;
import com.grassroots.entity.*;
import com.grassroots.exception.InvalidStageTransitionException;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrialServiceTest {

    @Mock
    private TrialRepository trialRepository;

    @Mock
    private AthleteRepository athleteRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PipelineEntryRepository pipelineEntryRepository;

    @Mock
    private PipelineStageHistoryRepository pipelineStageHistoryRepository;

    @Mock
    private PipelineTransitionService pipelineTransitionService;

    @Mock
    private NotificationService notificationService;

    private TrialService trialService;

    private User scoutUser;
    private User athleteUser;
    private Athlete athlete;

    @BeforeEach
    void setUp() {
        trialService = new TrialService(
                trialRepository,
                athleteRepository,
                userRepository,
                pipelineEntryRepository,
                pipelineStageHistoryRepository,
                pipelineTransitionService,
                notificationService
        );

        scoutUser = User.builder()
                .id(1L)
                .email("scout@radar.com")
                .name("Jose Scout")
                .role(Role.SCOUT)
                .build();

        athleteUser = User.builder()
                .id(2L)
                .email("athlete@radar.com")
                .name("Arjun Athlete")
                .role(Role.ATHLETE)
                .build();

        athlete = Athlete.builder()
                .id(10L)
                .user(athleteUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateUser(User user) {
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(user.getEmail(), null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("createTrial: Happy path creates trial and initial PipelineEntry")
    void createTrial_HappyPath_CreatesTrialAndPipelineEntry() {
        authenticateUser(scoutUser);

        LocalDateTime scheduledDate = LocalDateTime.now().plusDays(7);
        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(10L)
                .scheduledTime(scheduledDate)
                .location("Cooperage Ground, Mumbai")
                .notes("Bring turf boots")
                .build();

        when(athleteRepository.findById(10L)).thenReturn(Optional.of(athlete));
        when(trialRepository.existsByScoutIdAndAthleteIdAndStatusIn(eq(1L), eq(10L), any())).thenReturn(false);
        when(pipelineEntryRepository.findByScoutIdAndAthleteId(1L, 10L)).thenReturn(Optional.empty());

        PipelineEntry savedPipelineEntry = PipelineEntry.builder()
                .id(100L)
                .scout(scoutUser)
                .athlete(athlete)
                .currentStage(PipelineStage.INVITED)
                .build();
        when(pipelineEntryRepository.save(any(PipelineEntry.class))).thenReturn(savedPipelineEntry);

        Trial savedTrial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .pipelineEntry(savedPipelineEntry)
                .scheduledTime(scheduledDate)
                .location("Cooperage Ground, Mumbai")
                .status(TrialStatus.PENDING)
                .notes("Bring turf boots")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        when(trialRepository.save(any(Trial.class))).thenReturn(savedTrial);

        TrialResponse response = trialService.createTrial(request);

        assertNotNull(response);
        assertEquals(50L, response.getId());
        assertEquals(TrialStatus.PENDING, response.getStatus());
        assertEquals("Cooperage Ground, Mumbai", response.getLocation());
        assertEquals(10L, response.getAthleteId());
        assertEquals("Arjun Athlete", response.getAthleteName());
        assertEquals(100L, response.getPipelineEntryId());

        verify(pipelineStageHistoryRepository).save(any(PipelineStageHistory.class));
    }

    @Test
    @DisplayName("createTrial: Throws 409 if active trial already exists")
    void createTrial_ActiveTrialExists_ThrowsConflict() {
        authenticateUser(scoutUser);

        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(10L)
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Mumbai Stadium")
                .build();

        when(athleteRepository.findById(10L)).thenReturn(Optional.of(athlete));
        when(trialRepository.existsByScoutIdAndAthleteIdAndStatusIn(eq(1L), eq(10L), any())).thenReturn(true);

        assertThrows(InvalidStageTransitionException.class, () -> trialService.createTrial(request));
        verify(trialRepository, never()).save(any());
    }

    @Test
    @DisplayName("createTrial: Throws 404 if athlete does not exist")
    void createTrial_AthleteNotFound_ThrowsNotFound() {
        authenticateUser(scoutUser);

        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(999L)
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Mumbai Stadium")
                .build();

        when(athleteRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> trialService.createTrial(request));
    }

    @Test
    @DisplayName("acceptTrial: Happy path moves trial from PENDING to ACCEPTED")
    void acceptTrial_HappyPath_UpdatesToAccepted() {
        authenticateUser(athleteUser);

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .status(TrialStatus.PENDING)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .location("Delhi Ground")
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));
        when(trialRepository.save(any(Trial.class))).thenAnswer(i -> i.getArgument(0));

        TrialResponse response = trialService.acceptTrial(50L);

        assertEquals(TrialStatus.ACCEPTED, response.getStatus());
    }

    @Test
    @DisplayName("acceptTrial: Wrong athlete throws 403 AccessDeniedException")
    void acceptTrial_WrongAthlete_ThrowsForbidden() {
        User otherAthleteUser = User.builder().id(99L).email("other@radar.com").role(Role.ATHLETE).build();
        authenticateUser(otherAthleteUser);

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete) // Owned by athleteUser (id: 2)
                .status(TrialStatus.PENDING)
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));

        assertThrows(AccessDeniedException.class, () -> trialService.acceptTrial(50L));
    }

    @Test
    @DisplayName("acceptTrial: Non-PENDING trial throws 409 InvalidStageTransitionException")
    void acceptTrial_AlreadyAccepted_ThrowsConflict() {
        authenticateUser(athleteUser);

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .status(TrialStatus.ACCEPTED) // already accepted
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));

        assertThrows(InvalidStageTransitionException.class, () -> trialService.acceptTrial(50L));
    }

    @Test
    @DisplayName("requestReschedule: Sets RESCHEDULE_REQUESTED status and proposed time")
    void requestReschedule_HappyPath_UpdatesStatusAndProposedTime() {
        authenticateUser(athleteUser);

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .status(TrialStatus.PENDING)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .location("Delhi Ground")
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));
        when(trialRepository.save(any(Trial.class))).thenAnswer(i -> i.getArgument(0));

        LocalDateTime newTime = LocalDateTime.now().plusDays(5);
        RescheduleTrialRequest request = RescheduleTrialRequest.builder()
                .proposedTime(newTime)
                .reason("School examination on scheduled day")
                .build();

        TrialResponse response = trialService.requestReschedule(50L, request);

        assertEquals(TrialStatus.RESCHEDULE_REQUESTED, response.getStatus());
        assertEquals(newTime, response.getRescheduledTime());
        assertTrue(response.getNotes().contains("School examination on scheduled day"));
    }

    @Test
    @DisplayName("approveReschedule: Scout accepts proposed time, updates scheduledTime")
    void approveReschedule_HappyPath_AdoptsRescheduledTime() {
        authenticateUser(scoutUser);

        LocalDateTime proposedDate = LocalDateTime.now().plusDays(6);
        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .status(TrialStatus.RESCHEDULE_REQUESTED)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .rescheduledTime(proposedDate)
                .location("Delhi Ground")
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));
        when(trialRepository.save(any(Trial.class))).thenAnswer(i -> i.getArgument(0));

        TrialResponse response = trialService.approveReschedule(50L);

        assertEquals(TrialStatus.ACCEPTED, response.getStatus());
        assertEquals(proposedDate, response.getScheduledTime());
        assertNull(response.getRescheduledTime());
    }

    @Test
    @DisplayName("completeTrial: Marks COMPLETED and advances PipelineEntry to TRIAL_DONE")
    void completeTrial_HappyPath_MarksCompletedAndAdvancesPipeline() {
        authenticateUser(scoutUser);

        PipelineEntry entry = PipelineEntry.builder()
                .id(100L)
                .scout(scoutUser)
                .athlete(athlete)
                .currentStage(PipelineStage.INVITED)
                .build();

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .pipelineEntry(entry)
                .status(TrialStatus.ACCEPTED)
                .scheduledTime(LocalDateTime.now().minusDays(1))
                .location("Delhi Ground")
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));
        when(trialRepository.save(any(Trial.class))).thenAnswer(i -> i.getArgument(0));

        TrialResponse response = trialService.completeTrial(50L);

        assertEquals(TrialStatus.COMPLETED, response.getStatus());
        verify(pipelineTransitionService).transitionStage(
                eq(100L),
                eq(PipelineStage.TRIAL_DONE),
                eq(scoutUser),
                eq("Trial marked as completed")
        );
    }

    @Test
    @DisplayName("completeTrial: Throws 409 if trial is still PENDING")
    void completeTrial_TrialStillPending_ThrowsConflict() {
        authenticateUser(scoutUser);

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .status(TrialStatus.PENDING)
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));

        assertThrows(InvalidStageTransitionException.class, () -> trialService.completeTrial(50L));
    }

    @Test
    @DisplayName("cancelTrial: Scout cancels trial successfully")
    void cancelTrial_HappyPath_SetsCancelled() {
        authenticateUser(scoutUser);

        Trial trial = Trial.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .status(TrialStatus.PENDING)
                .location("Mumbai Ground")
                .build();

        when(trialRepository.findById(50L)).thenReturn(Optional.of(trial));
        when(trialRepository.save(any(Trial.class))).thenAnswer(i -> i.getArgument(0));

        TrialResponse response = trialService.cancelTrial(50L, CancelTrialRequest.builder().reason("Field unavailable").build());

        assertEquals(TrialStatus.CANCELLED, response.getStatus());
        assertTrue(response.getNotes().contains("Field unavailable"));
    }
}
