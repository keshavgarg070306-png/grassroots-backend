package com.grassroots.service;

import com.grassroots.entity.PipelineEntry;
import com.grassroots.entity.PipelineStage;
import com.grassroots.entity.PipelineStageHistory;
import com.grassroots.entity.User;
import com.grassroots.exception.InvalidStageTransitionException;
import com.grassroots.repository.PipelineEntryRepository;
import com.grassroots.repository.PipelineStageHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Authoritative service managing talent pipeline state machine rules and stage transition history.
 */
@Service
@RequiredArgsConstructor
public class PipelineTransitionService {

    private final PipelineEntryRepository pipelineEntryRepository;
    private final PipelineStageHistoryRepository pipelineStageHistoryRepository;

    /**
     * Authoritative map of allowable stage transitions.
     * Enforces that stages cannot be skipped (e.g., SPOTTED -> OFFERED is illegal).
     */
    private static final Map<PipelineStage, Set<PipelineStage>> VALID_TRANSITIONS = Map.of(
            PipelineStage.SPOTTED, Set.of(PipelineStage.INVITED),
            PipelineStage.INVITED, Set.of(PipelineStage.TRIAL_DONE, PipelineStage.SPOTTED),
            PipelineStage.TRIAL_DONE, Set.of(PipelineStage.SHORTLISTED),
            PipelineStage.SHORTLISTED, Set.of(PipelineStage.OFFERED, PipelineStage.TRIAL_DONE),
            PipelineStage.OFFERED, Set.of(PipelineStage.SHORTLISTED)
    );

    /**
     * Checks if a transition between two stages is valid according to the state machine rules.
     */
    public boolean isValidTransition(PipelineStage fromStage, PipelineStage toStage) {
        if (fromStage == null || toStage == null) {
            return false;
        }
        if (fromStage == toStage) {
            return false; // No-op transition
        }
        return VALID_TRANSITIONS.getOrDefault(fromStage, Collections.emptySet()).contains(toStage);
    }

    /**
     * Validates a transition and throws an InvalidStageTransitionException if illegal.
     */
    public void validateTransition(PipelineStage fromStage, PipelineStage toStage) {
        if (!isValidTransition(fromStage, toStage)) {
            throw new InvalidStageTransitionException(
                    String.format("Invalid stage transition from %s to %s. Permitted next stages: %s",
                            fromStage, toStage, getValidNextStages(fromStage))
            );
        }
    }

    /**
     * Returns the set of valid stages that can be transitioned to from the given current stage.
     */
    public Set<PipelineStage> getValidNextStages(PipelineStage currentStage) {
        if (currentStage == null) {
            return Collections.emptySet();
        }
        return VALID_TRANSITIONS.getOrDefault(currentStage, Collections.emptySet());
    }

    /**
     * Transitions an existing pipeline entry to a new stage, recording the movement in the audit history.
     */
    @Transactional
    public PipelineEntry transitionStage(Long pipelineEntryId, PipelineStage newStage, User movedBy, String reason) {
        PipelineEntry entry = pipelineEntryRepository.findById(pipelineEntryId)
                .orElseThrow(() -> new IllegalArgumentException("Pipeline entry not found with id: " + pipelineEntryId));

        PipelineStage currentStage = entry.getCurrentStage();
        validateTransition(currentStage, newStage);

        entry.setCurrentStage(newStage);
        PipelineEntry updatedEntry = pipelineEntryRepository.save(entry);

        PipelineStageHistory history = PipelineStageHistory.builder()
                .pipelineEntry(updatedEntry)
                .fromStage(currentStage)
                .toStage(newStage)
                .movedByUser(movedBy)
                .reason(reason)
                .build();
        pipelineStageHistoryRepository.save(history);

        return updatedEntry;
    }
}
