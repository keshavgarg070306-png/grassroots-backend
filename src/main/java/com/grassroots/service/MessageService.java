package com.grassroots.service;

import com.grassroots.dto.ConversationResponse;
import com.grassroots.dto.CustomPage;
import com.grassroots.dto.DirectMessageResponse;
import com.grassroots.entity.*;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.ConversationRepository;
import com.grassroots.repository.DirectMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageService {

    private final ConversationRepository conversationRepository;
    private final DirectMessageRepository directMessageRepository;
    private final NotificationService notificationService;

    @Transactional
    public DirectMessageResponse sendMessage(Long conversationId, String content, User sender) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found with ID: " + conversationId));

        Connection connection = conversation.getConnection();
        if (connection.getStatus() != ConnectionStatus.ACCEPTED) {
            throw new IllegalStateException("Direct messaging requires an ACCEPTED connection between scout and athlete");
        }

        boolean isScout = connection.getScout().getId().equals(sender.getId());
        boolean isAthlete = connection.getAthlete().getId().equals(sender.getId());
        if (!isScout && !isAthlete && sender.getRole() != Role.ADMIN) {
            throw new IllegalArgumentException("You are not a participant in this conversation");
        }

        User recipient = isScout ? connection.getAthlete() : connection.getScout();

        DirectMessage message = DirectMessage.builder()
                .conversation(conversation)
                .sender(sender)
                .content(content.trim())
                .isRead(false)
                .build();

        DirectMessage saved = directMessageRepository.save(message);
        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);

        try {
            notificationService.createNotification(
                    recipient,
                    "New Message",
                    sender.getName() + ": " + (content.length() > 60 ? content.substring(0, 57) + "..." : content),
                    "/messages"
            );
        } catch (Exception e) {
            log.warn("Failed to deliver new message notification: {}", e.getMessage());
        }

        return toMessageResponse(saved);
    }

    @Transactional
    public CustomPage<DirectMessageResponse> getMessages(Long conversationId, int page, int size, User user) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found with ID: " + conversationId));

        Connection connection = conversation.getConnection();
        boolean isScout = connection.getScout().getId().equals(user.getId());
        boolean isAthlete = connection.getAthlete().getId().equals(user.getId());
        if (!isScout && !isAthlete && user.getRole() != Role.ADMIN) {
            throw new IllegalArgumentException("You are not a participant in this conversation");
        }

        PageRequest pageable = PageRequest.of(page, size);
        Page<DirectMessage> messagePage = directMessageRepository.findByConversationId(conversationId, pageable);

        // Mark unread messages from other user as read
        messagePage.getContent().stream()
                .filter(m -> !m.getSender().getId().equals(user.getId()) && !m.isRead())
                .forEach(m -> {
                    m.setRead(true);
                    directMessageRepository.save(m);
                });

        Page<DirectMessageResponse> responsePage = messagePage.map(this::toMessageResponse);
        return new CustomPage<>(responsePage.getContent(), responsePage.getPageable(), responsePage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> getMyConversations(User user) {
        List<Conversation> conversations = conversationRepository.findUserConversations(user.getId());
        return conversations.stream()
                .map(c -> toConversationResponse(c, user))
                .collect(Collectors.toList());
    }

    private DirectMessageResponse toMessageResponse(DirectMessage m) {
        return DirectMessageResponse.builder()
                .id(m.getId())
                .conversationId(m.getConversation().getId())
                .senderId(m.getSender().getId())
                .senderName(m.getSender().getName())
                .senderUsername(m.getSender().getUsername())
                .content(m.getContent())
                .isRead(m.isRead())
                .createdAt(m.getCreatedAt())
                .build();
    }

    private ConversationResponse toConversationResponse(Conversation c, User currentUser) {
        Connection conn = c.getConnection();
        boolean isCurrentUserScout = conn.getScout().getId().equals(currentUser.getId());
        User otherUser = isCurrentUserScout ? conn.getAthlete() : conn.getScout();

        DirectMessage lastMsg = directMessageRepository.findFirstByConversationIdOrderByCreatedAtDesc(c.getId()).orElse(null);
        long unreadCount = directMessageRepository.countByConversationIdAndIsReadFalseAndSenderIdNot(c.getId(), currentUser.getId());

        return ConversationResponse.builder()
                .id(c.getId())
                .connectionId(conn.getId())
                .otherUserId(otherUser.getId())
                .otherUserName(otherUser.getName())
                .otherUserUsername(otherUser.getUsername())
                .otherUserRole(otherUser.getRole().name())
                .lastMessage(lastMsg != null ? lastMsg.getContent() : null)
                .lastMessageTime(lastMsg != null ? lastMsg.getCreatedAt() : c.getUpdatedAt())
                .unreadCount(unreadCount)
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}
