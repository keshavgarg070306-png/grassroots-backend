package com.grassroots.service;

import com.grassroots.dto.NotificationResponse;
import com.grassroots.dto.UnreadCountResponse;
import com.grassroots.entity.*;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.NotificationRepository;
import com.grassroots.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private NotificationService notificationService;

    private User athleteUser;
    private User scoutUser;
    private Athlete athlete;
    private Trial trial;
    private PipelineEntry pipelineEntry;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                notificationRepository,
                userRepository,
                messagingTemplate
        );

        athleteUser = User.builder()
                .id(10L)
                .email("athlete@radar.com")
                .name("Arjun Athlete")
                .role(Role.ATHLETE)
                .build();

        scoutUser = User.builder()
                .id(20L)
                .email("scout@radar.com")
                .name("Jose Scout")
                .role(Role.SCOUT)
                .build();

        athlete = Athlete.builder()
                .id(100L)
                .user(athleteUser)
                .sport("Football")
                .build();

        pipelineEntry = PipelineEntry.builder()
                .id(50L)
                .scout(scoutUser)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .build();

        trial = Trial.builder()
                .id(200L)
                .scout(scoutUser)
                .athlete(athlete)
                .pipelineEntry(pipelineEntry)
                .scheduledTime(LocalDateTime.of(2026, 11, 20, 10, 0))
                .location("Cooperage Ground, Mumbai")
                .status(TrialStatus.PENDING)
                .build();
    }

    private void authenticateAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), null, Collections.emptyList()));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    // =========================================================================
    // Domain Trigger Tests
    // =========================================================================

    @Test
    @DisplayName("notifyTrialInvited: dispatches TRIAL_INVITED to athlete user with formatted date and location")
    void notifyTrialInvited_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(1L);
            return n;
        });

        Notification result = notificationService.notifyTrialInvited(trial);

        assertNotNull(result);
        assertEquals(athleteUser, result.getUser());
        assertEquals("TRIAL_INVITED", result.getType());
        assertEquals(trial.getId(), result.getReferenceId());
        assertTrue(result.getMessage().contains("Jose Scout"));
        assertTrue(result.getMessage().contains("Cooperage Ground, Mumbai"));
        assertTrue(result.getMessage().contains("2026-11-20 10:00"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/10"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialAccepted: dispatches TRIAL_ACCEPTED to scout user")
    void notifyTrialAccepted_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(2L);
            return n;
        });

        Notification result = notificationService.notifyTrialAccepted(trial);

        assertNotNull(result);
        assertEquals(scoutUser, result.getUser());
        assertEquals("TRIAL_ACCEPTED", result.getType());
        assertTrue(result.getMessage().contains("Arjun Athlete"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/20"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialDeclined: dispatches TRIAL_DECLINED with reason to scout user")
    void notifyTrialDeclined_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(3L);
            return n;
        });

        Notification result = notificationService.notifyTrialDeclined(trial, "Exam clash");

        assertNotNull(result);
        assertEquals(scoutUser, result.getUser());
        assertEquals("TRIAL_DECLINED", result.getType());
        assertTrue(result.getMessage().contains("Exam clash"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/20"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialRescheduleRequested: dispatches TRIAL_RESCHEDULE_REQUESTED to scout")
    void notifyTrialRescheduleRequested_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(4L);
            return n;
        });

        LocalDateTime proposed = LocalDateTime.of(2026, 11, 25, 15, 30);
        Notification result = notificationService.notifyTrialRescheduleRequested(trial, proposed, "Travel delay");

        assertNotNull(result);
        assertEquals(scoutUser, result.getUser());
        assertEquals("TRIAL_RESCHEDULE_REQUESTED", result.getType());
        assertTrue(result.getMessage().contains("2026-11-25 15:30"));
        assertTrue(result.getMessage().contains("Travel delay"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/20"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialRescheduleApproved: dispatches TRIAL_RESCHEDULE_APPROVED to athlete")
    void notifyTrialRescheduleApproved_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(5L);
            return n;
        });

        Notification result = notificationService.notifyTrialRescheduleApproved(trial);

        assertNotNull(result);
        assertEquals(athleteUser, result.getUser());
        assertEquals("TRIAL_RESCHEDULE_APPROVED", result.getType());
        assertTrue(result.getMessage().contains("Jose Scout"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/10"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialRescheduleRejected: dispatches TRIAL_RESCHEDULE_REJECTED with reason to athlete")
    void notifyTrialRescheduleRejected_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(6L);
            return n;
        });

        Notification result = notificationService.notifyTrialRescheduleRejected(trial, "Facility unavailable");

        assertNotNull(result);
        assertEquals(athleteUser, result.getUser());
        assertEquals("TRIAL_RESCHEDULE_REJECTED", result.getType());
        assertTrue(result.getMessage().contains("Facility unavailable"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/10"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialCancelled: dispatches TRIAL_CANCELLED to recipient with reason")
    void notifyTrialCancelled_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(7L);
            return n;
        });

        Notification result = notificationService.notifyTrialCancelled(trial, scoutUser, "Rain postponement");

        assertNotNull(result);
        assertEquals(athleteUser, result.getUser());
        assertEquals("TRIAL_CANCELLED", result.getType());
        assertTrue(result.getMessage().contains("Rain postponement"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/10"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyTrialCompleted: dispatches TRIAL_COMPLETED to athlete")
    void notifyTrialCompleted_success() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(8L);
            return n;
        });

        Notification result = notificationService.notifyTrialCompleted(trial);

        assertNotNull(result);
        assertEquals(athleteUser, result.getUser());
        assertEquals("TRIAL_COMPLETED", result.getType());
        assertTrue(result.getMessage().contains("Jose Scout"));

        verify(messagingTemplate).convertAndSend(eq("/topic/notifications/10"), any(NotificationResponse.class));
    }

    @Test
    @DisplayName("notifyPipelineStageChanged: dispatches PIPELINE_STAGE_CHANGED for SHORTLISTED and OFFERED only")
    void notifyPipelineStageChanged_shortlistedAndOffered() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(9L);
            return n;
        });

        // 1. SHORTLISTED -> triggers notification
        Notification shortlistedNotif = notificationService.notifyPipelineStageChanged(pipelineEntry, PipelineStage.SHORTLISTED);
        assertNotNull(shortlistedNotif);
        assertEquals(athleteUser, shortlistedNotif.getUser());
        assertEquals("PIPELINE_STAGE_CHANGED", shortlistedNotif.getType());
        assertTrue(shortlistedNotif.getMessage().contains("shortlisted"));

        // 2. OFFERED -> triggers notification
        Notification offeredNotif = notificationService.notifyPipelineStageChanged(pipelineEntry, PipelineStage.OFFERED);
        assertNotNull(offeredNotif);
        assertEquals(athleteUser, offeredNotif.getUser());
        assertEquals("PIPELINE_STAGE_CHANGED", offeredNotif.getType());
        assertTrue(offeredNotif.getMessage().contains("offer"));

        // 3. Other stages -> ignored (returns null, no save, no WS)
        reset(notificationRepository, messagingTemplate);
        assertNull(notificationService.notifyPipelineStageChanged(pipelineEntry, PipelineStage.SPOTTED));
        assertNull(notificationService.notifyPipelineStageChanged(pipelineEntry, PipelineStage.INVITED));
        assertNull(notificationService.notifyPipelineStageChanged(pipelineEntry, PipelineStage.TRIAL_DONE));
        verifyNoInteractions(notificationRepository);
        verifyNoInteractions(messagingTemplate);
    }

    // =========================================================================
    // Failure Isolation Tests
    // =========================================================================

    @Test
    @DisplayName("createNotification: DB failure is caught and swallowed; returns null without throwing")
    void createNotification_dbFailure_swallowed() {
        when(notificationRepository.save(any(Notification.class))).thenThrow(new RuntimeException("DB Connection Timeout"));

        Notification result = assertDoesNotThrow(() ->
                notificationService.createNotification(athleteUser, "Title", "Message", "TEST", 1L)
        );

        assertNull(result);
        verifyNoInteractions(messagingTemplate);
    }

    @Test
    @DisplayName("createNotification: WebSocket failure is caught; DB entity is preserved and returned")
    void createNotification_wsFailure_swallowed() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(10L);
            return n;
        });
        doThrow(new RuntimeException("STOMP Client Disconnected"))
                .when(messagingTemplate).convertAndSend(anyString(), any(NotificationResponse.class));

        Notification result = assertDoesNotThrow(() ->
                notificationService.createNotification(athleteUser, "Title", "Message", "TEST", 1L)
        );

        assertNotNull(result);
        assertEquals(10L, result.getId());
        verify(notificationRepository).save(any(Notification.class));
    }

    // =========================================================================
    // REST API Tests
    // =========================================================================

    @Test
    @DisplayName("getMyNotifications: returns paginated notifications for logged in user")
    void getMyNotifications_success() {
        authenticateAs(athleteUser);

        Notification n1 = Notification.builder().id(1L).user(athleteUser).title("N1").isRead(false).build();
        Notification n2 = Notification.builder().id(2L).user(athleteUser).title("N2").isRead(true).build();
        Pageable pageable = PageRequest.of(0, 10);

        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(10L, pageable))
                .thenReturn(new PageImpl<>(List.of(n1, n2), pageable, 2));

        Page<NotificationResponse> result = notificationService.getMyNotifications(pageable, false);

        assertEquals(2, result.getTotalElements());
        assertEquals("N1", result.getContent().get(0).getTitle());
    }

    @Test
    @DisplayName("getMyNotifications: filters unread when unreadOnly is true")
    void getMyNotifications_unreadOnly() {
        authenticateAs(athleteUser);

        Notification n1 = Notification.builder().id(1L).user(athleteUser).title("N1").isRead(false).build();
        Pageable pageable = PageRequest.of(0, 10);

        when(notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDesc(10L, pageable))
                .thenReturn(new PageImpl<>(List.of(n1), pageable, 1));

        Page<NotificationResponse> result = notificationService.getMyNotifications(pageable, true);

        assertEquals(1, result.getTotalElements());
        assertFalse(result.getContent().get(0).isRead());
    }

    @Test
    @DisplayName("getUnreadCount: returns count of unread notifications for logged in user")
    void getUnreadCount_success() {
        authenticateAs(athleteUser);
        when(notificationRepository.countByUserIdAndIsReadFalse(10L)).thenReturn(5L);

        UnreadCountResponse response = notificationService.getUnreadCount();

        assertEquals(5L, response.getUnreadCount());
    }

    @Test
    @DisplayName("markAsRead: marks notification read for owner")
    void markAsRead_success() {
        authenticateAs(athleteUser);

        Notification notification = Notification.builder()
                .id(1L)
                .user(athleteUser)
                .title("Invite")
                .isRead(false)
                .build();

        when(notificationRepository.findById(1L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse response = notificationService.markAsRead(1L);

        assertTrue(response.isRead());
        verify(notificationRepository).save(notification);
    }

    @Test
    @DisplayName("markAsRead: throws 404 when notification does not exist")
    void markAsRead_notFound() {
        authenticateAs(athleteUser);
        when(notificationRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> notificationService.markAsRead(999L));
    }

    @Test
    @DisplayName("markAsRead: throws 403 Forbidden when notification belongs to another user")
    void markAsRead_forbidden() {
        authenticateAs(athleteUser); // logged in as athlete (id=10)

        Notification scoutNotification = Notification.builder()
                .id(1L)
                .user(scoutUser) // owned by scout (id=20)
                .title("Scout Note")
                .isRead(false)
                .build();

        when(notificationRepository.findById(1L)).thenReturn(Optional.of(scoutNotification));

        assertThrows(AccessDeniedException.class, () -> notificationService.markAsRead(1L));
        verify(notificationRepository, never()).save(any());
    }

    @Test
    @DisplayName("markAllAsRead: executes bulk update for current user")
    void markAllAsRead_success() {
        authenticateAs(athleteUser);

        notificationService.markAllAsRead();

        verify(notificationRepository).markAllAsReadForUser(10L);
    }
}
