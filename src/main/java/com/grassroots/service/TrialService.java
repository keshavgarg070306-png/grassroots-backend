package com.grassroots.service;

import com.grassroots.dto.*;
import com.grassroots.entity.*;
import com.grassroots.exception.InvalidStageTransitionException;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TrialService {

    private final TrialRepository trialRepository;
    private final AthleteRepository athleteRepository;
    private final UserRepository userRepository;
    private final PipelineEntryRepository pipelineEntryRepository;
    private final PipelineStageHistoryRepository pipelineStageHistoryRepository;
    private final PipelineTransitionService pipelineTransitionService;
    private final NotificationService notificationService;

    private static final List<TrialStatus> ACTIVE_STATUSES = List.of(
            TrialStatus.PENDING,
            TrialStatus.ACCEPTED,
            TrialStatus.RESCHEDULE_REQUESTED
    );

    /**
     * Scout schedules a new physical trial invitation with an athlete.
     * Enforces that no conflicting active trial exists, and links/moves the athlete's PipelineEntry to INVITED.
     */
    @Transactional
    public TrialResponse createTrial(CreateTrialRequest request) {
        User scout = currentUser();
        Athlete athlete = athleteRepository.findById(request.getAthleteId())
                .orElseThrow(() -> new ResourceNotFoundException("Athlete not found with id: " + request.getAthleteId()));

        // Edge case: prevent inviting the same athlete twice if an active trial is pending or scheduled
        if (trialRepository.existsByScoutIdAndAthleteIdAndStatusIn(scout.getId(), athlete.getId(), ACTIVE_STATUSES)) {
            throw new InvalidStageTransitionException("An active trial invitation already exists for this athlete");
        }

        // Pipeline integration: find or create PipelineEntry and ensure stage is moved to INVITED
        PipelineEntry pipelineEntry = pipelineEntryRepository.findByScoutIdAndAthleteId(scout.getId(), athlete.getId())
                .orElseGet(() -> {
                    PipelineEntry newEntry = PipelineEntry.builder()
                            .scout(scout)
                            .athlete(athlete)
                            .currentStage(PipelineStage.INVITED)
                            .notes(request.getNotes())
                            .build();
                    PipelineEntry savedEntry = pipelineEntryRepository.save(newEntry);

                    // Record initial audit entry
                    PipelineStageHistory initialHistory = PipelineStageHistory.builder()
                            .pipelineEntry(savedEntry)
                            .fromStage(null)
                            .toStage(PipelineStage.INVITED)
                            .movedByUser(scout)
                            .reason("Trial invitation scheduled")
                            .build();
                    pipelineStageHistoryRepository.save(initialHistory);

                    return savedEntry;
                });

        if (pipelineEntry.getCurrentStage() == PipelineStage.SPOTTED) {
            pipelineEntry = pipelineTransitionService.transitionStage(
                    pipelineEntry.getId(),
                    PipelineStage.INVITED,
                    scout,
                    "Trial invitation scheduled"
            );
        }

        Trial trial = Trial.builder()
                .scout(scout)
                .athlete(athlete)
                .pipelineEntry(pipelineEntry)
                .scheduledTime(request.getScheduledTime())
                .location(request.getLocation())
                .status(TrialStatus.PENDING)
                .notes(request.getNotes())
                .build();

        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialInvited(saved);
        return toResponse(saved);
    }

    /**
     * Retrieves trials created by the currently authenticated scout, with optional status filter.
     */
    public List<TrialResponse> getMyScoutTrials(TrialStatus status) {
        User scout = currentUser();
        List<Trial> trials = (status != null)
                ? trialRepository.findByScoutIdAndStatusOrderByScheduledTimeDesc(scout.getId(), status)
                : trialRepository.findByScoutIdOrderByScheduledTimeDesc(scout.getId());
        return trials.stream().map(this::toResponse).toList();
    }

    /**
     * Retrieves trial invitations received by the currently authenticated athlete, with optional status filter.
     */
    public List<TrialResponse> getMyAthleteTrials(TrialStatus status) {
        Athlete athlete = currentAthlete();
        List<Trial> trials = (status != null)
                ? trialRepository.findByAthleteIdAndStatusOrderByScheduledTimeDesc(athlete.getId(), status)
                : trialRepository.findByAthleteIdOrderByScheduledTimeDesc(athlete.getId());
        return trials.stream().map(this::toResponse).toList();
    }

    /**
     * Athlete accepts a pending trial invitation.
     */
    @Transactional
    public TrialResponse acceptTrial(Long trialId) {
        Trial trial = findTrialOrThrow(trialId);
        assertAthleteOwnership(trial);

        if (trial.getStatus() != TrialStatus.PENDING) {
            throw new InvalidStageTransitionException(
                    "Only PENDING trials can be accepted. Current status: " + trial.getStatus()
            );
        }

        trial.setStatus(TrialStatus.ACCEPTED);
        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialAccepted(saved);
        return toResponse(saved);
    }

    /**
     * Athlete declines a pending trial invitation.
     */
    @Transactional
    public TrialResponse declineTrial(Long trialId, DeclineTrialRequest request) {
        Trial trial = findTrialOrThrow(trialId);
        assertAthleteOwnership(trial);

        if (trial.getStatus() != TrialStatus.PENDING) {
            throw new InvalidStageTransitionException(
                    "Only PENDING trials can be declined. Current status: " + trial.getStatus()
            );
        }

        trial.setStatus(TrialStatus.DECLINED);
        if (request != null && request.getReason() != null && !request.getReason().isBlank()) {
            String noteUpdate = (trial.getNotes() != null ? trial.getNotes() + "\n" : "") +
                    "[Decline Reason]: " + request.getReason();
            trial.setNotes(noteUpdate);
        }

        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialDeclined(saved, request != null ? request.getReason() : null);
        return toResponse(saved);
    }

    /**
     * Athlete requests a reschedule for a pending trial invitation.
     */
    @Transactional
    public TrialResponse requestReschedule(Long trialId, RescheduleTrialRequest request) {
        Trial trial = findTrialOrThrow(trialId);
        assertAthleteOwnership(trial);

        if (trial.getStatus() != TrialStatus.PENDING) {
            throw new InvalidStageTransitionException(
                    "Only PENDING trials can be requested for reschedule. Current status: " + trial.getStatus()
            );
        }

        trial.setStatus(TrialStatus.RESCHEDULE_REQUESTED);
        trial.setRescheduledTime(request.getProposedTime());
        String noteUpdate = (trial.getNotes() != null ? trial.getNotes() + "\n" : "") +
                "[Reschedule Requested]: " + request.getReason();
        trial.setNotes(noteUpdate);

        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialRescheduleRequested(saved, request.getProposedTime(), request.getReason());
        return toResponse(saved);
    }

    /**
     * Scout approves a reschedule request proposed by the athlete.
     */
    @Transactional
    public TrialResponse approveReschedule(Long trialId) {
        Trial trial = findTrialOrThrow(trialId);
        assertScoutOwnership(trial);

        if (trial.getStatus() != TrialStatus.RESCHEDULE_REQUESTED) {
            throw new InvalidStageTransitionException(
                    "Only RESCHEDULE_REQUESTED trials can be approved. Current status: " + trial.getStatus()
            );
        }

        if (trial.getRescheduledTime() == null) {
            throw new IllegalStateException("Trial has no proposed reschedule time to approve");
        }

        trial.setScheduledTime(trial.getRescheduledTime());
        trial.setRescheduledTime(null);
        trial.setStatus(TrialStatus.ACCEPTED);

        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialRescheduleApproved(saved);
        return toResponse(saved);
    }

    /**
     * Scout rejects a reschedule request proposed by the athlete.
     */
    @Transactional
    public TrialResponse rejectReschedule(Long trialId, RejectRescheduleRequest request) {
        Trial trial = findTrialOrThrow(trialId);
        assertScoutOwnership(trial);

        if (trial.getStatus() != TrialStatus.RESCHEDULE_REQUESTED) {
            throw new InvalidStageTransitionException(
                    "Only RESCHEDULE_REQUESTED trials can be rejected. Current status: " + trial.getStatus()
            );
        }

        trial.setStatus(TrialStatus.DECLINED);
        if (request != null && request.getReason() != null && !request.getReason().isBlank()) {
            String noteUpdate = (trial.getNotes() != null ? trial.getNotes() + "\n" : "") +
                    "[Reschedule Rejected]: " + request.getReason();
            trial.setNotes(noteUpdate);
        }

        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialRescheduleRejected(saved, request != null ? request.getReason() : null);
        return toResponse(saved);
    }

    /**
     * Scout cancels a trial. Allowed from PENDING, ACCEPTED, or RESCHEDULE_REQUESTED.
     */
    @Transactional
    public TrialResponse cancelTrial(Long trialId, CancelTrialRequest request) {
        User scout = currentUser();
        Trial trial = findTrialOrThrow(trialId);
        assertScoutOwnership(trial);

        if (trial.getStatus() == TrialStatus.COMPLETED || trial.getStatus() == TrialStatus.CANCELLED || trial.getStatus() == TrialStatus.DECLINED) {
            throw new InvalidStageTransitionException(
                    "Trial is already " + trial.getStatus() + " and cannot be cancelled"
            );
        }

        trial.setStatus(TrialStatus.CANCELLED);
        if (request != null && request.getReason() != null && !request.getReason().isBlank()) {
            String noteUpdate = (trial.getNotes() != null ? trial.getNotes() + "\n" : "") +
                    "[Cancellation Reason]: " + request.getReason();
            trial.setNotes(noteUpdate);
        }

        Trial saved = trialRepository.save(trial);
        notificationService.notifyTrialCancelled(saved, scout, request != null ? request.getReason() : null);
        return toResponse(saved);
    }

    /**
     * Scout marks a trial as COMPLETED.
     * Transitions the athlete's PipelineEntry from INVITED to TRIAL_DONE.
     */
    @Transactional
    public TrialResponse completeTrial(Long trialId) {
        Trial trial = findTrialOrThrow(trialId);
        assertScoutOwnership(trial);

        if (trial.getStatus() != TrialStatus.ACCEPTED) {
            throw new InvalidStageTransitionException(
                    "Only ACCEPTED trials can be marked as COMPLETED. Current status: " + trial.getStatus()
            );
        }

        trial.setStatus(TrialStatus.COMPLETED);
        Trial updatedTrial = trialRepository.save(trial);

        // Move pipeline entry from INVITED to TRIAL_DONE
        PipelineEntry entry = trial.getPipelineEntry();
        if (entry != null && entry.getCurrentStage() == PipelineStage.INVITED) {
            pipelineTransitionService.transitionStage(
                    entry.getId(),
                    PipelineStage.TRIAL_DONE,
                    currentUser(),
                    "Trial marked as completed"
            );
        }

        notificationService.notifyTrialCompleted(updatedTrial);
        return toResponse(updatedTrial);
    }

    // --- Helpers ---

    private Trial findTrialOrThrow(Long trialId) {
        return trialRepository.findById(trialId)
                .orElseThrow(() -> new ResourceNotFoundException("Trial not found with id: " + trialId));
    }

    private void assertScoutOwnership(Trial trial) {
        User scout = currentUser();
        if (!trial.getScout().getId().equals(scout.getId())) {
            throw new AccessDeniedException("You do not own this trial");
        }
    }

    private void assertAthleteOwnership(Trial trial) {
        User current = currentUser();
        if (!trial.getAthlete().getUser().getId().equals(current.getId())) {
            throw new AccessDeniedException("You are not the invited athlete for this trial");
        }
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    private Athlete currentAthlete() {
        User user = currentUser();
        return athleteRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Athlete profile not found for user: " + user.getId()));
    }

    private TrialResponse toResponse(Trial t) {
        return TrialResponse.builder()
                .id(t.getId())
                .scoutId(t.getScout().getId())
                .scoutName(t.getScout().getName())
                .scoutEmail(t.getScout().getEmail())
                .athleteId(t.getAthlete().getId())
                .athleteName(t.getAthlete().getUser().getName())
                .sport(t.getAthlete().getSport())
                .pipelineEntryId(t.getPipelineEntry() != null ? t.getPipelineEntry().getId() : null)
                .scheduledTime(t.getScheduledTime())
                .location(t.getLocation())
                .status(t.getStatus())
                .notes(t.getNotes())
                .rescheduledTime(t.getRescheduledTime())
                .createdAt(t.getCreatedAt())
                .updatedAt(t.getUpdatedAt())
                .build();
    }
}
