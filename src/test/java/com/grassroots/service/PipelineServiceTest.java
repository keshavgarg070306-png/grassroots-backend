package com.grassroots.service;

import com.grassroots.dto.*;
import com.grassroots.entity.*;
import com.grassroots.exception.InvalidStageTransitionException;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PipelineServiceTest {

    // --- Mocks -----------------------------------------------------------------

    @Mock private PipelineEntryRepository pipelineEntryRepository;
    @Mock private PipelineStageHistoryRepository pipelineStageHistoryRepository;
    @Mock private AthleteRepository athleteRepository;
    @Mock private UserRepository userRepository;
    @Mock private TrialRepository trialRepository;
    @Mock private PipelineTransitionService pipelineTransitionService;
    @Mock private NotificationService notificationService;

    private PipelineService pipelineService;

    // --- Test fixtures ----------------------------------------------------------

    private User scoutUser;
    private User otherScoutUser;
    private Athlete athlete;

    @BeforeEach
    void setUp() {
        pipelineService = new PipelineService(
                pipelineEntryRepository,
                pipelineStageHistoryRepository,
                athleteRepository,
                userRepository,
                trialRepository,
                pipelineTransitionService,
                notificationService
        );

        scoutUser = User.builder()
                .id(1L)
                .email("scout@radar.com")
                .name("Jose Scout")
                .role(Role.SCOUT)
                .build();

        otherScoutUser = User.builder()
                .id(99L)
                .email("other@radar.com")
                .name("Other Scout")
                .role(Role.SCOUT)
                .build();

        User athleteUser = User.builder()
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
                .city("Mumbai")
                .state("Maharashtra")
                .build();

        // Wire the security context to scoutUser
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        scoutUser.getEmail(), null, Collections.emptyList()));
        when(userRepository.findByEmail(scoutUser.getEmail()))
                .thenReturn(Optional.of(scoutUser));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // -------------------------------------------------------------------------
    // 1. addToPipeline — happy path
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("addToPipeline — success creates SPOTTED entry and audit record")
    void addToPipeline_success() {
        AddToPipelineRequest request = new AddToPipelineRequest(athlete.getId(), "Promising winger");
        when(athleteRepository.findById(athlete.getId())).thenReturn(Optional.of(athlete));
        when(pipelineEntryRepository.existsByScoutIdAndAthleteId(scoutUser.getId(), athlete.getId()))
                .thenReturn(false);

        PipelineEntry saved = PipelineEntry.builder()
                .id(100L)
                .scout(scoutUser)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .notes("Promising winger")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        when(pipelineEntryRepository.save(any(PipelineEntry.class))).thenReturn(saved);
        when(pipelineStageHistoryRepository.save(any())).thenReturn(null);
        when(pipelineTransitionService.getValidNextStages(PipelineStage.SPOTTED))
                .thenReturn(Set.of(PipelineStage.INVITED));

        PipelineEntryResponse response = pipelineService.addToPipeline(request);

        assertEquals(PipelineStage.SPOTTED, response.getCurrentStage());
        assertEquals("Promising winger", response.getNotes());
        verify(pipelineEntryRepository).save(any(PipelineEntry.class));
        verify(pipelineStageHistoryRepository).save(any());
    }

    // -------------------------------------------------------------------------
    // 2. addToPipeline — duplicate throws 409
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("addToPipeline — duplicate athlete in pipeline throws InvalidStageTransitionException")
    void addToPipeline_duplicate_throws409() {
        AddToPipelineRequest request = new AddToPipelineRequest(athlete.getId(), null);
        when(athleteRepository.findById(athlete.getId())).thenReturn(Optional.of(athlete));
        when(pipelineEntryRepository.existsByScoutIdAndAthleteId(scoutUser.getId(), athlete.getId()))
                .thenReturn(true);

        InvalidStageTransitionException ex = assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineService.addToPipeline(request));
        assertTrue(ex.getMessage().contains("already in your pipeline"));
    }

    // -------------------------------------------------------------------------
    // 3. addToPipeline — athlete not found throws 404
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("addToPipeline — unknown athleteId throws ResourceNotFoundException")
    void addToPipeline_athleteNotFound_throws404() {
        AddToPipelineRequest request = new AddToPipelineRequest(999L, null);
        when(athleteRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> pipelineService.addToPipeline(request));
    }

    // -------------------------------------------------------------------------
    // 4. moveStage — valid transition succeeds
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("moveStage — SPOTTED to INVITED succeeds and returns updated entry")
    void moveStage_validTransition_succeeds() {
        PipelineEntry entry = buildEntry(PipelineStage.SPOTTED);
        MoveStageRequest request = new MoveStageRequest(PipelineStage.INVITED, "Trial scheduled");

        when(pipelineEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));

        PipelineEntry updated = buildEntry(PipelineStage.INVITED);
        when(pipelineTransitionService.transitionStage(entry.getId(), PipelineStage.INVITED, scoutUser, "Trial scheduled"))
                .thenReturn(updated);
        when(trialRepository.findLatestTrialStatusByEntryIds(List.of(entry.getId())))
                .thenReturn(Collections.emptyList());
        when(pipelineTransitionService.getValidNextStages(PipelineStage.INVITED))
                .thenReturn(Set.of(PipelineStage.TRIAL_DONE, PipelineStage.SPOTTED));

        PipelineEntryResponse response = pipelineService.moveStage(entry.getId(), request);
        assertEquals(PipelineStage.INVITED, response.getCurrentStage());
    }

    // -------------------------------------------------------------------------
    // 5. moveStage — same stage throws 409
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("moveStage — same stage throws InvalidStageTransitionException")
    void moveStage_sameStage_throws409() {
        PipelineEntry entry = buildEntry(PipelineStage.SPOTTED);
        MoveStageRequest request = new MoveStageRequest(PipelineStage.SPOTTED, null);

        when(pipelineEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));

        assertThrows(InvalidStageTransitionException.class,
                () -> pipelineService.moveStage(entry.getId(), request));
        verifyNoInteractions(pipelineTransitionService); // must not even reach the service
    }

    // -------------------------------------------------------------------------
    // 6. moveStage — illegal jump delegated to PipelineTransitionService
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("moveStage — illegal jump is propagated from PipelineTransitionService")
    void moveStage_illegalJump_propagatesException() {
        PipelineEntry entry = buildEntry(PipelineStage.SPOTTED);
        MoveStageRequest request = new MoveStageRequest(PipelineStage.OFFERED, null);

        when(pipelineEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));
        when(pipelineTransitionService.transitionStage(entry.getId(), PipelineStage.OFFERED, scoutUser, null))
                .thenThrow(new InvalidStageTransitionException("Invalid stage transition from SPOTTED to OFFERED"));

        assertThrows(InvalidStageTransitionException.class,
                () -> pipelineService.moveStage(entry.getId(), request));
    }

    // -------------------------------------------------------------------------
    // 7. moveStage — wrong owner throws 403
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("moveStage — wrong scout owner throws AccessDeniedException")
    void moveStage_wrongOwner_throws403() {
        // Entry owned by otherScoutUser, but current auth is scoutUser
        PipelineEntry entry = PipelineEntry.builder()
                .id(100L)
                .scout(otherScoutUser)      // different owner
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        MoveStageRequest request = new MoveStageRequest(PipelineStage.INVITED, null);

        when(pipelineEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));

        assertThrows(AccessDeniedException.class,
                () -> pipelineService.moveStage(entry.getId(), request));
    }

    // -------------------------------------------------------------------------
    // 8. moveStage — entry not found throws 404
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("moveStage — missing entry throws ResourceNotFoundException")
    void moveStage_entryNotFound_throws404() {
        when(pipelineEntryRepository.findById(999L)).thenReturn(Optional.empty());
        MoveStageRequest request = new MoveStageRequest(PipelineStage.INVITED, null);

        assertThrows(ResourceNotFoundException.class,
                () -> pipelineService.moveStage(999L, request));
    }

    // -------------------------------------------------------------------------
    // 9. updateNotes — success
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("updateNotes — notes replaced successfully")
    void updateNotes_success() {
        PipelineEntry entry = buildEntry(PipelineStage.SPOTTED);
        UpdateNotesRequest request = new UpdateNotesRequest("Updated private note");

        when(pipelineEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));
        when(pipelineEntryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(trialRepository.findLatestTrialStatusByEntryIds(any())).thenReturn(Collections.emptyList());
        when(pipelineTransitionService.getValidNextStages(PipelineStage.SPOTTED))
                .thenReturn(Set.of(PipelineStage.INVITED));

        PipelineEntryResponse response = pipelineService.updateNotes(entry.getId(), request);
        assertEquals("Updated private note", response.getNotes());
    }

    // -------------------------------------------------------------------------
    // 10. removePipelineEntry — success
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("removePipelineEntry — entry deleted successfully")
    void removePipelineEntry_success() {
        PipelineEntry entry = buildEntry(PipelineStage.SPOTTED);
        when(pipelineEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));

        pipelineService.removePipelineEntry(entry.getId());

        verify(pipelineEntryRepository).delete(entry);
    }

    // -------------------------------------------------------------------------
    // 11. getGroupedPipeline — all 5 stage keys always present
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("getGroupedPipeline — returns all 5 stage keys even when pipeline is empty")
    void getGroupedPipeline_allStagesPresent_whenEmpty() {
        when(pipelineEntryRepository.findAllByScoutIdWithAthleteAndUser(scoutUser.getId()))
                .thenReturn(Collections.emptyList());

        Map<PipelineStage, List<PipelineCardResponse>> grouped =
                pipelineService.getGroupedPipeline();

        assertEquals(5, grouped.size());
        for (PipelineStage stage : PipelineStage.values()) {
            assertTrue(grouped.containsKey(stage), "Missing stage key: " + stage);
            assertTrue(grouped.get(stage).isEmpty());
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private PipelineEntry buildEntry(PipelineStage stage) {
        return PipelineEntry.builder()
                .id(100L)
                .scout(scoutUser)
                .athlete(athlete)
                .currentStage(stage)
                .notes("Test note")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
