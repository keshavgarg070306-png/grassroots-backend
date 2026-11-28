package com.grassroots.service;

import com.grassroots.dto.*;
import com.grassroots.entity.*;
import com.grassroots.exception.InvalidStageTransitionException;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Business logic for a scout's talent pipeline.
 * Delegates all stage-transition rule enforcement to PipelineTransitionService;
 * this service handles ownership, deduplication, mapping, and N+1-safe queries.
 */
@Service
@RequiredArgsConstructor
public class PipelineService {

    private final PipelineEntryRepository pipelineEntryRepository;
    private final PipelineStageHistoryRepository pipelineStageHistoryRepository;
    private final AthleteRepository athleteRepository;
    private final UserRepository userRepository;
    private final TrialRepository trialRepository;
    private final PipelineTransitionService pipelineTransitionService;
    private final NotificationService notificationService;

    // -------------------------------------------------------------------------
    // 1. Add athlete to pipeline (stage = SPOTTED)
    // -------------------------------------------------------------------------

    /**
     * Adds an athlete to the scout's pipeline at stage SPOTTED.
     * Throws 409 if the athlete is already in this scout's pipeline.
     * Throws 404 if the athleteId does not exist.
     */
    @Transactional
    public PipelineEntryResponse addToPipeline(AddToPipelineRequest request) {
        User scout = currentUser();
        Athlete athlete = athleteRepository.findById(request.getAthleteId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Athlete not found with id: " + request.getAthleteId()));

        // Idempotency guard — one entry per (scout, athlete) pair
        if (pipelineEntryRepository.existsByScoutIdAndAthleteId(scout.getId(), athlete.getId())) {
            throw new InvalidStageTransitionException(
                    "Athlete is already in your pipeline");
        }

        PipelineEntry entry = PipelineEntry.builder()
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .notes(request.getNotes())
                .build();
        PipelineEntry saved = pipelineEntryRepository.save(entry);

        // Record initial audit history (null fromStage = first-ever placement)
        PipelineStageHistory initialHistory = PipelineStageHistory.builder()
                .pipelineEntry(saved)
                .fromStage(null)
                .toStage(PipelineStage.SPOTTED)
                .movedByUser(scout)
                .reason("Added to pipeline")
                .build();
        pipelineStageHistoryRepository.save(initialHistory);

        return toResponse(saved, null);
    }

    // -------------------------------------------------------------------------
    // 2. Paginated list with optional sport / stage filters
    // -------------------------------------------------------------------------

    /**
     * Returns a paginated list of the scout's pipeline entries.
     * Filters by sport and/or stage when provided; null values skip the filter.
     * JOIN FETCH inside the repository query eliminates N+1 for athlete/user access.
     */
    @Transactional(readOnly = true)
    public Page<PipelineEntryResponse> getMyPipeline(PipelineStage stage, String sport, Pageable pageable) {
        User scout = currentUser();
        Page<PipelineEntry> page = pipelineEntryRepository.findByScoutIdWithFilters(
                scout.getId(), stage, sport, pageable);

        // Resolve latest trial status for all entries in this page (2nd DB call, not N calls)
        Map<Long, TrialStatus> latestStatuses = resolveLatestTrialStatuses(
                page.getContent().stream().map(PipelineEntry::getId).collect(Collectors.toList()));

        return page.map(e -> toResponse(e, latestStatuses.get(e.getId())));
    }

    // -------------------------------------------------------------------------
    // 3. Grouped Kanban view — all 5 stage keys always present
    // -------------------------------------------------------------------------

    /**
     * Returns the scout's full pipeline grouped by stage, suitable for the Kanban board.
     * All five stage keys are always present in the map (empty list if no entries at that stage).
     * Uses 2 DB queries total regardless of pipeline size (no N+1).
     */
    @Transactional(readOnly = true)
    public Map<PipelineStage, List<PipelineCardResponse>> getGroupedPipeline() {
        User scout = currentUser();

        // Query 1: bulk JOIN FETCH of all entries with athlete + user
        List<PipelineEntry> entries = pipelineEntryRepository
                .findAllByScoutIdWithAthleteAndUser(scout.getId());

        // Query 2: latest trial statuses for all pipeline entry IDs in one round-trip
        List<Long> entryIds = entries.stream().map(PipelineEntry::getId).collect(Collectors.toList());
        Map<Long, TrialStatus> latestStatuses = entryIds.isEmpty()
                ? Collections.emptyMap()
                : resolveLatestTrialStatuses(entryIds);

        // Group by stage — seed all five keys so the UI always receives a full structure
        Map<PipelineStage, List<PipelineCardResponse>> grouped = new EnumMap<>(PipelineStage.class);
        for (PipelineStage stage : PipelineStage.values()) {
            grouped.put(stage, new ArrayList<>());
        }

        entries.forEach(e -> grouped.get(e.getCurrentStage())
                .add(toCardResponse(e, latestStatuses.get(e.getId()))));

        return grouped;
    }

    // -------------------------------------------------------------------------
    // 4. Move stage
    // -------------------------------------------------------------------------

    /**
     * Moves a pipeline entry to a new stage.
     * Delegates all transition rule validation to PipelineTransitionService.
     * Throws 403 if the scout does not own the entry, 404 if not found,
     * 409 if the transition is invalid (same stage or illegal jump).
     */
    @Transactional
    public PipelineEntryResponse moveStage(Long entryId, MoveStageRequest request) {
        User scout = currentUser();
        PipelineEntry entry = findEntryOrThrow(entryId);
        assertScoutOwnership(entry, scout);

        // Same-stage move is a no-op and not allowed
        if (entry.getCurrentStage() == request.getNewStage()) {
            throw new InvalidStageTransitionException(
                    "Entry is already in stage " + request.getNewStage());
        }

        // Delegate to PipelineTransitionService — the single source of truth for rules
        PipelineEntry updated = pipelineTransitionService.transitionStage(
                entryId,
                request.getNewStage(),
                scout,
                request.getReason());

        notificationService.notifyPipelineStageChanged(updated, request.getNewStage());

        return toResponse(updated, resolveLatestTrialStatus(updated.getId()));
    }

    // -------------------------------------------------------------------------
    // 5. Stage history
    // -------------------------------------------------------------------------

    /**
     * Returns the full stage-transition history for a pipeline entry, oldest first.
     * Throws 403 if not the owning scout, 404 if not found.
     */
    @Transactional(readOnly = true)
    public List<StageHistoryResponse> getStageHistory(Long entryId) {
        User scout = currentUser();
        PipelineEntry entry = findEntryOrThrow(entryId);
        assertScoutOwnership(entry, scout);

        return pipelineStageHistoryRepository
                .findByPipelineEntryIdOrderByCreatedAtDesc(entryId)
                .stream()
                .map(this::toHistoryResponse)
                .collect(Collectors.toList());
    }

    // -------------------------------------------------------------------------
    // 6. Update notes
    // -------------------------------------------------------------------------

    /**
     * Replaces the private notes on a pipeline entry.
     * Notes are scout-private and never exposed outside the owning scout's account.
     * Null notes clears the field.
     */
    @Transactional
    public PipelineEntryResponse updateNotes(Long entryId, UpdateNotesRequest request) {
        User scout = currentUser();
        PipelineEntry entry = findEntryOrThrow(entryId);
        assertScoutOwnership(entry, scout);

        entry.setNotes(request.getNotes());
        PipelineEntry saved = pipelineEntryRepository.save(entry);
        return toResponse(saved, resolveLatestTrialStatus(saved.getId()));
    }

    // -------------------------------------------------------------------------
    // 7. Remove from pipeline
    // -------------------------------------------------------------------------

    /**
     * Removes an athlete from the scout's pipeline.
     * Linked trials remain intact (pipeline_entry_id set to NULL via ON DELETE SET NULL DDL).
     * Throws 403 if not the owning scout, 404 if not found.
     */
    @Transactional
    public void removePipelineEntry(Long entryId) {
        User scout = currentUser();
        PipelineEntry entry = findEntryOrThrow(entryId);
        assertScoutOwnership(entry, scout);

        // Cascade to stage history is handled by ON DELETE CASCADE in the DDL (V2 migration)
        pipelineEntryRepository.delete(entry);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private PipelineEntry findEntryOrThrow(Long entryId) {
        return pipelineEntryRepository.findById(entryId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Pipeline entry not found with id: " + entryId));
    }

    private void assertScoutOwnership(PipelineEntry entry, User scout) {
        if (!entry.getScout().getId().equals(scout.getId())) {
            throw new AccessDeniedException(
                    "You do not own this pipeline entry");
        }
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    /**
     * Resolves the latest trial status for a single pipeline entry (1 query).
     * Used on write-path responses where we only have one entry.
     */
    private TrialStatus resolveLatestTrialStatus(Long entryId) {
        Map<Long, TrialStatus> map = resolveLatestTrialStatuses(List.of(entryId));
        return map.get(entryId);
    }

    /**
     * Bulk-resolves the latest trial status for a list of pipeline entry IDs.
     * One DB query regardless of list size — prevents N+1 on grouped/paginated endpoints.
     */
    private Map<Long, TrialStatus> resolveLatestTrialStatuses(List<Long> entryIds) {
        if (entryIds == null || entryIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Object[]> rows = trialRepository.findLatestTrialStatusByEntryIds(entryIds);
        Map<Long, TrialStatus> result = new HashMap<>();
        for (Object[] row : rows) {
            Long entryId = (Long) row[0];
            TrialStatus status = (TrialStatus) row[1];
            result.put(entryId, status);
        }
        return result;
    }

    private PipelineEntryResponse toResponse(PipelineEntry e, TrialStatus latestTrialStatus) {
        Athlete athlete = e.getAthlete();
        User athleteUser = athlete.getUser();
        return PipelineEntryResponse.builder()
                .id(e.getId())
                .scoutId(e.getScout().getId())
                .scoutName(e.getScout().getName())
                .athleteId(athlete.getId())
                .athleteName(athleteUser.getName())
                .athleteEmail(athleteUser.getEmail())
                .sport(athlete.getSport())
                .city(athlete.getCity())
                .state(athlete.getState())
                .photoUrl(athlete.getPhotoUrl())
                .currentStage(e.getCurrentStage())
                .notes(e.getNotes())
                .latestTrialStatus(latestTrialStatus)
                .validNextStages(pipelineTransitionService.getValidNextStages(e.getCurrentStage()))
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private PipelineCardResponse toCardResponse(PipelineEntry e, TrialStatus latestTrialStatus) {
        Athlete athlete = e.getAthlete();
        return PipelineCardResponse.builder()
                .id(e.getId())
                .scoutId(e.getScout().getId())
                .athleteId(athlete.getId())
                .athleteName(athlete.getUser().getName())
                .sport(athlete.getSport())
                .city(athlete.getCity())
                .photoUrl(athlete.getPhotoUrl())
                .currentStage(e.getCurrentStage())
                .notes(e.getNotes())
                .latestTrialStatus(latestTrialStatus)
                .validNextStages(pipelineTransitionService.getValidNextStages(e.getCurrentStage()))
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private StageHistoryResponse toHistoryResponse(com.grassroots.entity.PipelineStageHistory h) {
        return StageHistoryResponse.builder()
                .id(h.getId())
                .pipelineEntryId(h.getPipelineEntry().getId())
                .fromStage(h.getFromStage())
                .toStage(h.getToStage())
                .movedByUserId(h.getMovedByUser().getId())
                .movedByUserName(h.getMovedByUser().getName())
                .reason(h.getReason())
                .createdAt(h.getCreatedAt())
                .build();
    }
}
