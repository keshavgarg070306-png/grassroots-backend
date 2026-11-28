package com.grassroots.service;

import com.grassroots.entity.*;
import com.grassroots.exception.InvalidStageTransitionException;
import com.grassroots.repository.PipelineEntryRepository;
import com.grassroots.repository.PipelineStageHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PipelineTransitionServiceTest {

    @Mock
    private PipelineEntryRepository pipelineEntryRepository;

    @Mock
    private PipelineStageHistoryRepository pipelineStageHistoryRepository;

    private PipelineTransitionService pipelineTransitionService;

    @BeforeEach
    void setUp() {
        pipelineTransitionService = new PipelineTransitionService(
                pipelineEntryRepository,
                pipelineStageHistoryRepository
        );
    }

    @Test
    @DisplayName("Valid transition: SPOTTED to INVITED succeeds")
    void isValidTransition_SpottedToInvited_ReturnsTrue() {
        assertTrue(pipelineTransitionService.isValidTransition(PipelineStage.SPOTTED, PipelineStage.INVITED));
        assertDoesNotThrow(() -> pipelineTransitionService.validateTransition(PipelineStage.SPOTTED, PipelineStage.INVITED));
    }

    @Test
    @DisplayName("Valid transition: INVITED to TRIAL_DONE and back to SPOTTED succeed")
    void isValidTransition_InvitedNextStages_ReturnTrue() {
        assertTrue(pipelineTransitionService.isValidTransition(PipelineStage.INVITED, PipelineStage.TRIAL_DONE));
        assertTrue(pipelineTransitionService.isValidTransition(PipelineStage.INVITED, PipelineStage.SPOTTED));
    }

    @Test
    @DisplayName("Valid transition: TRIAL_DONE to SHORTLISTED succeeds")
    void isValidTransition_TrialDoneToShortlisted_ReturnsTrue() {
        assertTrue(pipelineTransitionService.isValidTransition(PipelineStage.TRIAL_DONE, PipelineStage.SHORTLISTED));
    }

    @Test
    @DisplayName("Valid transition: SHORTLISTED to OFFERED succeeds")
    void isValidTransition_ShortlistedToOffered_ReturnsTrue() {
        assertTrue(pipelineTransitionService.isValidTransition(PipelineStage.SHORTLISTED, PipelineStage.OFFERED));
    }

    @Test
    @DisplayName("Invalid jump: SPOTTED directly to OFFERED throws InvalidStageTransitionException")
    void validateTransition_SpottedToOffered_ThrowsException() {
        assertFalse(pipelineTransitionService.isValidTransition(PipelineStage.SPOTTED, PipelineStage.OFFERED));
        InvalidStageTransitionException ex = assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineTransitionService.validateTransition(PipelineStage.SPOTTED, PipelineStage.OFFERED)
        );
        assertTrue(ex.getMessage().contains("Invalid stage transition from SPOTTED to OFFERED"));
    }

    @Test
    @DisplayName("Invalid jump: SPOTTED directly to SHORTLISTED throws InvalidStageTransitionException")
    void validateTransition_SpottedToShortlisted_ThrowsException() {
        assertFalse(pipelineTransitionService.isValidTransition(PipelineStage.SPOTTED, PipelineStage.SHORTLISTED));
        assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineTransitionService.validateTransition(PipelineStage.SPOTTED, PipelineStage.SHORTLISTED)
        );
    }

    @Test
    @DisplayName("Invalid jump: SPOTTED directly to TRIAL_DONE throws InvalidStageTransitionException")
    void validateTransition_SpottedToTrialDone_ThrowsException() {
        assertFalse(pipelineTransitionService.isValidTransition(PipelineStage.SPOTTED, PipelineStage.TRIAL_DONE));
        assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineTransitionService.validateTransition(PipelineStage.SPOTTED, PipelineStage.TRIAL_DONE)
        );
    }

    @Test
    @DisplayName("Invalid jump: TRIAL_DONE directly to OFFERED throws InvalidStageTransitionException")
    void validateTransition_TrialDoneToOffered_ThrowsException() {
        assertFalse(pipelineTransitionService.isValidTransition(PipelineStage.TRIAL_DONE, PipelineStage.OFFERED));
        assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineTransitionService.validateTransition(PipelineStage.TRIAL_DONE, PipelineStage.OFFERED)
        );
    }

    @Test
    @DisplayName("Self-transition: SPOTTED to SPOTTED returns false and throws exception")
    void validateTransition_SelfTransition_ThrowsException() {
        assertFalse(pipelineTransitionService.isValidTransition(PipelineStage.SPOTTED, PipelineStage.SPOTTED));
        assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineTransitionService.validateTransition(PipelineStage.SPOTTED, PipelineStage.SPOTTED)
        );
    }

    @Test
    @DisplayName("Null transitions return false and throw exception")
    void validateTransition_NullStage_ThrowsException() {
        assertFalse(pipelineTransitionService.isValidTransition(null, PipelineStage.INVITED));
        assertFalse(pipelineTransitionService.isValidTransition(PipelineStage.SPOTTED, null));
        assertThrows(
                InvalidStageTransitionException.class,
                () -> pipelineTransitionService.validateTransition(null, PipelineStage.INVITED)
        );
    }

    @Test
    @DisplayName("getValidNextStages returns expected allowed stages")
    void getValidNextStages_ReturnsCorrectSet() {
        assertEquals(Set.of(PipelineStage.INVITED), pipelineTransitionService.getValidNextStages(PipelineStage.SPOTTED));
        assertEquals(Set.of(PipelineStage.TRIAL_DONE, PipelineStage.SPOTTED), pipelineTransitionService.getValidNextStages(PipelineStage.INVITED));
        assertEquals(Set.of(PipelineStage.SHORTLISTED), pipelineTransitionService.getValidNextStages(PipelineStage.TRIAL_DONE));
        assertEquals(Set.of(PipelineStage.OFFERED, PipelineStage.TRIAL_DONE), pipelineTransitionService.getValidNextStages(PipelineStage.SHORTLISTED));
    }

    @Test
    @DisplayName("transitionStage updates entry and persists audit history record")
    void transitionStage_HappyPath_UpdatesEntryAndPersistsHistory() {
        User scout = User.builder().id(1L).email("scout@test.com").name("Scout Jose").role(Role.SCOUT).build();
        Athlete athlete = Athlete.builder().id(10L).sport("Football").build();
        PipelineEntry entry = PipelineEntry.builder()
                .id(100L)
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .build();

        when(pipelineEntryRepository.findById(100L)).thenReturn(Optional.of(entry));
        when(pipelineEntryRepository.save(any(PipelineEntry.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PipelineEntry updated = pipelineTransitionService.transitionStage(
                100L,
                PipelineStage.INVITED,
                scout,
                "Promising winger, inviting for weekend trial"
        );

        assertEquals(PipelineStage.INVITED, updated.getCurrentStage());
        verify(pipelineEntryRepository).save(entry);

        ArgumentCaptor<PipelineStageHistory> historyCaptor = ArgumentCaptor.forClass(PipelineStageHistory.class);
        verify(pipelineStageHistoryRepository).save(historyCaptor.capture());

        PipelineStageHistory savedHistory = historyCaptor.getValue();
        assertEquals(PipelineStage.SPOTTED, savedHistory.getFromStage());
        assertEquals(PipelineStage.INVITED, savedHistory.getToStage());
        assertEquals(scout, savedHistory.getMovedByUser());
        assertEquals("Promising winger, inviting for weekend trial", savedHistory.getReason());
    }
}
