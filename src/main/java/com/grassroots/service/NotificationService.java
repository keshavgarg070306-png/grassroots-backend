package com.grassroots.service;

import com.grassroots.dto.NotificationResponse;
import com.grassroots.dto.UnreadCountResponse;
import com.grassroots.entity.*;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.NotificationRepository;
import com.grassroots.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Centralized service for in-app notification persistence, WebSocket push delivery,
 * and user notification inbox management.
 * All notification messages and titles are built authoritatively here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String UNREAD_CACHE_PREFIX = "user:unread_notifs:";

    // =========================================================================
    // Core Creation & Dispatch (Non-blocking / Isolated)
    // =========================================================================

    public Notification createNotification(User user, String title, String message, String type) {
        return createNotification(user, title, message, type, null);
    }

    /**
     * Persists notification within the caller's transaction (Propagation.REQUIRED).
     * If notification persistence fails, throws an exception to roll back the caller's transaction
     * (used by atomic business operations such as shortlisting).
     */
    @Transactional
    public Notification createNotificationRequired(User user, String title, String message, String type, Long referenceId) {
        if (user == null) {
            log.warn("Cannot create notification for null user (type={}, title={})", type, title);
            return null;
        }

        Notification notification = Notification.builder()
                .user(user)
                .title(title)
                .message(message)
                .type(type)
                .referenceId(referenceId)
                .isRead(false)
                .build();

        Notification saved = notificationRepository.save(notification);
        incrementUnreadCache(user.getId());

        // Real-time WebSocket push (isolated so WebSocket push issues never abort the DB transaction)
        try {
            NotificationResponse payload = toResponse(saved);
            messagingTemplate.convertAndSend("/topic/notifications/" + user.getId(), payload);
        } catch (Exception e) {
            log.warn("Failed to push real-time WebSocket notification to user {}: {}", user.getId(), e.getMessage());
        }

        return saved;
    }

    /**
     * Persists notification and pushes via STOMP broker.
     * Uses REQUIRES_NEW propagation and try/catch so notification failures never roll back
     * or block the calling trial/pipeline operation.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Notification createNotification(User user, String title, String message, String type, Long referenceId) {
        if (user == null) {
            log.warn("Cannot create notification for null user (type={}, title={})", type, title);
            return null;
        }

        Notification saved = null;
        try {
            Notification notification = Notification.builder()
                    .user(user)
                    .title(title)
                    .message(message)
                    .type(type)
                    .referenceId(referenceId)
                    .isRead(false)
                    .build();

            saved = notificationRepository.save(notification);
            incrementUnreadCache(user.getId());
        } catch (Exception e) {
            log.error("Failed to persist notification for user {}: {}", user.getId(), e.getMessage(), e);
            return null;
        }

        // Real-time WebSocket push (wrapped separately so push failures never fail DB persistence)
        try {
            NotificationResponse payload = toResponse(saved);
            log.debug("Pushing WebSocket notification to /topic/notifications/{}: {}", user.getId(), payload.getTitle());
            messagingTemplate.convertAndSend("/topic/notifications/" + user.getId(), payload);
        } catch (Exception e) {
            log.warn("Failed to push real-time WebSocket notification to user {}: {}", user.getId(), e.getMessage());
        }

        return saved;
    }

    // =========================================================================
    // Domain Trigger Methods (Authoritative Notification Text Builders)
    // =========================================================================

    public Notification notifyTrialInvited(Trial trial) {
        if (trial == null || trial.getAthlete() == null || trial.getAthlete().getUser() == null) return null;
        String scoutName = trial.getScout() != null ? trial.getScout().getName() : "A Scout";
        String timeStr = formatTime(trial.getScheduledTime());
        String location = trial.getLocation() != null ? trial.getLocation() : "TBD";

        String title = "New Trial Invitation";
        String message = "Scout " + scoutName + " has invited you to a trial on " + timeStr + " at " + location + ".";
        return createNotification(trial.getAthlete().getUser(), title, message, "TRIAL_INVITED", trial.getId());
    }

    public Notification notifyTrialAccepted(Trial trial) {
        if (trial == null || trial.getScout() == null) return null;
        String athleteName = (trial.getAthlete() != null && trial.getAthlete().getUser() != null)
                ? trial.getAthlete().getUser().getName()
                : "An Athlete";
        String timeStr = formatTime(trial.getScheduledTime());

        String title = "Trial Accepted";
        String message = athleteName + " has accepted your trial invitation for " + timeStr + ".";
        return createNotification(trial.getScout(), title, message, "TRIAL_ACCEPTED", trial.getId());
    }

    public Notification notifyTrialDeclined(Trial trial, String reason) {
        if (trial == null || trial.getScout() == null) return null;
        String athleteName = (trial.getAthlete() != null && trial.getAthlete().getUser() != null)
                ? trial.getAthlete().getUser().getName()
                : "An Athlete";

        String title = "Trial Declined";
        String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason : "";
        String message = athleteName + " has declined your trial invitation." + reasonSuffix;
        return createNotification(trial.getScout(), title, message, "TRIAL_DECLINED", trial.getId());
    }

    public Notification notifyTrialRescheduleRequested(Trial trial, LocalDateTime proposedTime, String reason) {
        if (trial == null || trial.getScout() == null) return null;
        String athleteName = (trial.getAthlete() != null && trial.getAthlete().getUser() != null)
                ? trial.getAthlete().getUser().getName()
                : "An Athlete";
        String timeStr = formatTime(proposedTime != null ? proposedTime : trial.getRescheduledTime());

        String title = "Reschedule Requested";
        String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason : "";
        String message = athleteName + " requested to reschedule trial to " + timeStr + "." + reasonSuffix;
        return createNotification(trial.getScout(), title, message, "TRIAL_RESCHEDULE_REQUESTED", trial.getId());
    }

    public Notification notifyTrialRescheduleApproved(Trial trial) {
        if (trial == null || trial.getAthlete() == null || trial.getAthlete().getUser() == null) return null;
        String scoutName = trial.getScout() != null ? trial.getScout().getName() : "A Scout";
        String timeStr = formatTime(trial.getScheduledTime());

        String title = "Trial Rescheduled";
        String message = "Scout " + scoutName + " approved your reschedule request. New trial time: " + timeStr + ".";
        return createNotification(trial.getAthlete().getUser(), title, message, "TRIAL_RESCHEDULE_APPROVED", trial.getId());
    }

    public Notification notifyTrialRescheduleRejected(Trial trial, String reason) {
        if (trial == null || trial.getAthlete() == null || trial.getAthlete().getUser() == null) return null;
        String scoutName = trial.getScout() != null ? trial.getScout().getName() : "A Scout";

        String title = "Reschedule Declined";
        String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason : "";
        String message = "Scout " + scoutName + " rejected your reschedule request." + reasonSuffix;
        return createNotification(trial.getAthlete().getUser(), title, message, "TRIAL_RESCHEDULE_REJECTED", trial.getId());
    }

    public Notification notifyTrialCancelled(Trial trial, User cancelledBy, String reason) {
        if (trial == null) return null;

        User recipient;
        if (cancelledBy != null && trial.getScout() != null && cancelledBy.getId().equals(trial.getScout().getId())) {
            recipient = (trial.getAthlete() != null) ? trial.getAthlete().getUser() : null;
        } else {
            recipient = trial.getScout();
        }

        if (recipient == null) return null;

        String cancellerName = cancelledBy != null ? cancelledBy.getName() : "The organizer";
        String timeStr = formatTime(trial.getScheduledTime());
        String reasonSuffix = (reason != null && !reason.isBlank()) ? " Reason: " + reason : "";

        String title = "Trial Cancelled";
        String message = cancellerName + " cancelled the trial scheduled for " + timeStr + "." + reasonSuffix;
        return createNotification(recipient, title, message, "TRIAL_CANCELLED", trial.getId());
    }

    public Notification notifyTrialCompleted(Trial trial) {
        if (trial == null || trial.getAthlete() == null || trial.getAthlete().getUser() == null) return null;
        String scoutName = trial.getScout() != null ? trial.getScout().getName() : "A Scout";

        String title = "Trial Completed";
        String message = "Your trial with Scout " + scoutName + " has been marked completed.";
        return createNotification(trial.getAthlete().getUser(), title, message, "TRIAL_COMPLETED", trial.getId());
    }

    public Notification notifyPipelineStageChanged(PipelineEntry entry, PipelineStage toStage) {
        // Enforce explicit requirement: ONLY for SHORTLISTED and OFFERED
        if (toStage != PipelineStage.SHORTLISTED && toStage != PipelineStage.OFFERED) {
            return null;
        }

        if (entry == null || entry.getAthlete() == null || entry.getAthlete().getUser() == null) return null;
        String scoutName = entry.getScout() != null ? entry.getScout().getName() : "A Scout";

        String title;
        String message;
        if (toStage == PipelineStage.OFFERED) {
            title = "Contract Offer Extended";
            message = "Congratulations! Scout " + scoutName + " has extended a formal offer to you in their talent pipeline.";
        } else {
            title = "Shortlisted in Pipeline";
            message = "Scout " + scoutName + " has shortlisted you in their talent pipeline.";
        }

        return createNotification(entry.getAthlete().getUser(), title, message, "PIPELINE_STAGE_CHANGED", entry.getId());
    }

    // =========================================================================
    // REST API Operations (User Inbox & Unread Counter)
    // =========================================================================

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(Pageable pageable, boolean unreadOnly) {
        User user = currentUser();
        Page<Notification> page = unreadOnly
                ? notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDesc(user.getId(), pageable)
                : notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId(), pageable);
        return page.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount() {
        User user = currentUser();
        String cacheKey = UNREAD_CACHE_PREFIX + user.getId();

        if (redisTemplate != null) {
            try {
                String cached = redisTemplate.opsForValue().get(cacheKey);
                if (cached != null) {
                    return new UnreadCountResponse(Long.parseLong(cached));
                }
            } catch (Exception ignored) {}
        }

        long count = notificationRepository.countByUserIdAndIsReadFalse(user.getId());

        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(cacheKey, String.valueOf(count), Duration.ofMinutes(10));
            } catch (Exception ignored) {}
        }

        return new UnreadCountResponse(count);
    }

    @Transactional
    public NotificationResponse markAsRead(Long id) {
        User user = currentUser();
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + id));

        // Ownership enforcement (IDOR protection)
        if (!notification.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("You are not authorized to access this notification");
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
            evictUnreadCache(user.getId());
        }

        return toResponse(notification);
    }

    @Transactional
    public void markAllAsRead() {
        User user = currentUser();
        notificationRepository.markAllAsReadForUser(user.getId());
        evictUnreadCache(user.getId());
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    public NotificationResponse toResponse(Notification n) {
        if (n == null) return null;
        return NotificationResponse.builder()
                .id(n.getId())
                .title(n.getTitle())
                .message(n.getMessage())
                .type(n.getType())
                .referenceId(n.getReferenceId())
                .isRead(n.isRead())
                .createdAt(n.getCreatedAt())
                .build();
    }

    private String formatTime(LocalDateTime time) {
        return time != null ? time.format(DATE_FORMATTER) : "Scheduled Date";
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }

    private void incrementUnreadCache(Long userId) {
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().increment(UNREAD_CACHE_PREFIX + userId);
            } catch (Exception ignored) {}
        }
    }

    private void evictUnreadCache(Long userId) {
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(UNREAD_CACHE_PREFIX + userId);
            } catch (Exception ignored) {}
        }
    }
}
