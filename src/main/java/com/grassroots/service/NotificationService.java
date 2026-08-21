package com.grassroots.service;

import com.grassroots.dto.NotificationResponse;
import com.grassroots.entity.Notification;
import com.grassroots.entity.User;
import com.grassroots.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public Notification createNotification(User user, String title, String message, String type) {
        // 1. Database persistence (Guarantee history is preserved first)
        Notification notification = Notification.builder()
                .user(user)
                .title(title)
                .message(message)
                .type(type)
                .isRead(false)
                .build();
        Notification saved = notificationRepository.save(notification);

        // 2. Real-time push (Push failure must not cause transaction fallback or data loss)
        try {
            NotificationResponse payload = NotificationResponse.builder()
                    .id(saved.getId())
                    .title(saved.getTitle())
                    .message(saved.getMessage())
                    .type(saved.getType())
                    .isRead(saved.isRead())
                    .createdAt(saved.getCreatedAt())
                    .build();

            System.out.println("DEBUG WS SENDING TO: /topic/notifications/" + user.getId() + ", title=" + saved.getTitle());
            messagingTemplate.convertAndSend("/topic/notifications/" + user.getId(), payload);
        } catch (Exception e) {
            // Log warning but let method succeed normally
            System.err.println("Failed to push real-time WebSocket notification to user " + user.getId() + ": " + e.getMessage());
        }

        return saved;
    }
}
