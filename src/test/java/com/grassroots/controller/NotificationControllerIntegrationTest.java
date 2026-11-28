package com.grassroots.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.grassroots.entity.Notification;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.NotificationRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class NotificationControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private JwtUtil jwtUtil;

    private User athleteUser;
    private User otherUser;
    private String athleteToken;
    private String otherToken;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        userRepository.deleteAll();

        athleteUser = userRepository.save(User.builder()
                .name("Arjun Athlete")
                .email("arjun@radar.com")
                .passwordHash("hash")
                .role(Role.ATHLETE)
                .emailVerified(true)
                .provider("LOCAL")
                .build());

        otherUser = userRepository.save(User.builder()
                .name("Other User")
                .email("other@radar.com")
                .passwordHash("hash")
                .role(Role.SCOUT)
                .emailVerified(true)
                .provider("LOCAL")
                .build());

        athleteToken = "Bearer " + jwtUtil.generateToken(athleteUser.getEmail(), athleteUser.getRole().name());
        otherToken = "Bearer " + jwtUtil.generateToken(otherUser.getEmail(), otherUser.getRole().name());
    }

    private Notification createNotification(User user, String title, String type, boolean isRead) {
        return notificationRepository.save(Notification.builder()
                .user(user)
                .title(title)
                .message("Test message for " + title)
                .type(type)
                .referenceId(100L)
                .isRead(isRead)
                .createdAt(LocalDateTime.now())
                .build());
    }

    @Test
    @DisplayName("GET /api/notifications: returns paginated list of logged-in user's notifications")
    void getMyNotifications_success() throws Exception {
        createNotification(athleteUser, "Notif 1", "TRIAL_INVITED", false);
        createNotification(athleteUser, "Notif 2", "PIPELINE_STAGE_CHANGED", true);
        createNotification(otherUser, "Other Notif", "TRIAL_ACCEPTED", false);

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", athleteToken)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.content[0].title", notNullValue()));
    }

    @Test
    @DisplayName("GET /api/notifications?unreadOnly=true: returns only unread notifications")
    void getMyNotifications_unreadOnly() throws Exception {
        createNotification(athleteUser, "Unread Notif", "TRIAL_INVITED", false);
        createNotification(athleteUser, "Read Notif", "PIPELINE_STAGE_CHANGED", true);

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", athleteToken)
                        .param("unreadOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title", is("Unread Notif")))
                .andExpect(jsonPath("$.content[0].read", is(false)));
    }

    @Test
    @DisplayName("GET /api/notifications/unread-count: returns accurate unread count")
    void getUnreadCount_success() throws Exception {
        createNotification(athleteUser, "Unread 1", "TRIAL_INVITED", false);
        createNotification(athleteUser, "Unread 2", "TRIAL_ACCEPTED", false);
        createNotification(athleteUser, "Read 1", "TRIAL_COMPLETED", true);

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", athleteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount", is(2)));
    }

    @Test
    @DisplayName("PATCH /api/notifications/{id}/read: marks notification read for owner")
    void markAsRead_success() throws Exception {
        Notification notif = createNotification(athleteUser, "Trial Invite", "TRIAL_INVITED", false);

        mockMvc.perform(patch("/api/notifications/{id}/read", notif.getId())
                        .header("Authorization", athleteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(notif.getId().intValue())))
                .andExpect(jsonPath("$.read", is(true)));

        Notification updated = notificationRepository.findById(notif.getId()).orElseThrow();
        assertTrue(updated.isRead());
    }

    @Test
    @DisplayName("POST /api/notifications/{id}/read: POST alternative marks notification read")
    void markAsReadPost_success() throws Exception {
        Notification notif = createNotification(athleteUser, "Trial Invite", "TRIAL_INVITED", false);

        mockMvc.perform(post("/api/notifications/{id}/read", notif.getId())
                        .header("Authorization", athleteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read", is(true)));
    }

    @Test
    @DisplayName("PATCH /api/notifications/{id}/read: returns 403 Forbidden when accessing another user's notification")
    void markAsRead_forbidden_otherUser() throws Exception {
        Notification otherNotif = createNotification(otherUser, "Other Invite", "TRIAL_INVITED", false);

        mockMvc.perform(patch("/api/notifications/{id}/read", otherNotif.getId())
                        .header("Authorization", athleteToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PATCH /api/notifications/99999/read: returns 404 Not Found for non-existent notification")
    void markAsRead_notFound() throws Exception {
        mockMvc.perform(patch("/api/notifications/99999/read")
                        .header("Authorization", athleteToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /api/notifications/read-all: marks all unread notifications read for current user")
    void markAllAsRead_success() throws Exception {
        createNotification(athleteUser, "Notif 1", "TRIAL_INVITED", false);
        createNotification(athleteUser, "Notif 2", "TRIAL_ACCEPTED", false);
        createNotification(otherUser, "Other Notif", "TRIAL_DECLINED", false);

        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", athleteToken))
                .andExpect(status().isOk());

        assertEquals(0, notificationRepository.countByUserIdAndIsReadFalse(athleteUser.getId()));
        assertEquals(1, notificationRepository.countByUserIdAndIsReadFalse(otherUser.getId()));
    }

    @Test
    @DisplayName("GET /api/notifications: returns 401/403 when unauthenticated")
    void getMyNotifications_unauthenticated() throws Exception {
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isForbidden());
    }
}
