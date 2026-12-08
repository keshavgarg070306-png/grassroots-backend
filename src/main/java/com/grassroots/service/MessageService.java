package com.grassroots.service;

import com.grassroots.dto.ConversationResponse;
import com.grassroots.dto.CustomPage;
import com.grassroots.dto.DirectMessageResponse;
import com.grassroots.entity.*;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.ConversationRepository;
import com.grassroots.repository.DirectMessageRepository;
import com.grassroots.repository.ScoutProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageService {

    private final ConversationRepository conversationRepository;
    private final DirectMessageRepository directMessageRepository;
    private final NotificationService notificationService;

    @Autowired(required = false)
    private SimpMessagingTemplate messagingTemplate;

    @Autowired(required = false)
    private AthleteRepository athleteRepository;

    @Autowired(required = false)
    private ScoutProfileRepository scoutProfileRepository;

    @Transactional
    public DirectMessageResponse sendMessage(Long conversationId, String content, User sender) {
        if (content == null || content.trim().isEmpty()) {
            throw new IllegalArgumentException("Message content cannot be empty");
        }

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

        DirectMessageResponse messageResponse = toMessageResponse(saved);

        // Push real-time message over WebSocket to conversation subscribers & both users' inbox streams
        if (messagingTemplate != null) {
            try {
                messagingTemplate.convertAndSend("/topic/conversations/" + conversationId, messageResponse);
                messagingTemplate.convertAndSend(
                        "/topic/user-messages/" + recipient.getId(),
                        toConversationResponse(conversation, recipient)
                );
                messagingTemplate.convertAndSend(
                        "/topic/user-messages/" + sender.getId(),
                        toConversationResponse(conversation, sender)
                );
            } catch (Exception e) {
                log.warn("Failed to broadcast WebSocket message for conversation {}: {}", conversationId, e.getMessage());
            }
        }

        try {
            notificationService.createNotification(
                    recipient,
                    "New Message",
                    sender.getName() + ": " + (content.length() > 60 ? content.substring(0, 57) + "..." : content),
                    "/messages?conversationId=" + conversationId,
                    conversationId
            );
        } catch (Exception e) {
            log.warn("Failed to deliver new message notification: {}", e.getMessage());
        }

        return messageResponse;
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
        List<DirectMessage> unreadMessages = messagePage.getContent().stream()
                .filter(m -> !m.getSender().getId().equals(user.getId()) && !m.isRead())
                .collect(Collectors.toList());

        if (!unreadMessages.isEmpty()) {
            unreadMessages.forEach(m -> {
                m.setRead(true);
                directMessageRepository.save(m);
            });
            broadcastReadReceipt(conversationId, user.getId());
        }

        Page<DirectMessageResponse> responsePage = messagePage.map(this::toMessageResponse);
        return new CustomPage<>(responsePage.getContent(), responsePage.getPageable(), responsePage.getTotalElements());
    }

    @Transactional
    public void markConversationAsRead(Long conversationId, User user) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found with ID: " + conversationId));

        Connection connection = conversation.getConnection();
        boolean isScout = connection.getScout().getId().equals(user.getId());
        boolean isAthlete = connection.getAthlete().getId().equals(user.getId());
        if (!isScout && !isAthlete && user.getRole() != Role.ADMIN) {
            throw new IllegalArgumentException("You are not a participant in this conversation");
        }

        Page<DirectMessage> messagePage = directMessageRepository.findByConversationId(conversationId, PageRequest.of(0, 100));
        boolean anyMarked = false;
        for (DirectMessage m : messagePage.getContent()) {
            if (!m.getSender().getId().equals(user.getId()) && !m.isRead()) {
                m.setRead(true);
                directMessageRepository.save(m);
                anyMarked = true;
            }
        }
        if (anyMarked) {
            broadcastReadReceipt(conversationId, user.getId());
        }
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> getMyConversations(User user) {
        List<Conversation> conversations = conversationRepository.findUserConversations(user.getId());
        return conversations.stream()
                .map(c -> toConversationResponse(c, user))
                .collect(Collectors.toList());
    }

    public ConversationResponse toConversationResponse(Conversation c, User currentUser) {
        Connection conn = c.getConnection();
        boolean isCurrentUserScout = conn.getScout().getId().equals(currentUser.getId());
        User otherUser = isCurrentUserScout ? conn.getAthlete() : conn.getScout();

        DirectMessage lastMsg = directMessageRepository.findFirstByConversationIdOrderByCreatedAtDesc(c.getId()).orElse(null);
        long unreadCount = directMessageRepository.countByConversationIdAndIsReadFalseAndSenderIdNot(c.getId(), currentUser.getId());

        String otherUserPhoto = null;
        String otherUserSubtitle = otherUser.getRole() == Role.SCOUT ? "Talent Scout" : "Verified Athlete";

        if (otherUser.getRole() == Role.ATHLETE && athleteRepository != null) {
            var athleteOpt = athleteRepository.findByUserId(otherUser.getId());
            if (athleteOpt.isPresent()) {
                Athlete a = athleteOpt.get();
                otherUserPhoto = a.getPhotoUrl();
                if (a.getSport() != null) {
                    otherUserSubtitle = a.getCity() != null
                            ? a.getSport() + " • " + a.getCity()
                            : a.getSport();
                }
            }
        } else if (otherUser.getRole() == Role.SCOUT && scoutProfileRepository != null) {
            var scoutOpt = scoutProfileRepository.findByUserId(otherUser.getId());
            if (scoutOpt.isPresent() && scoutOpt.get().getOrganization() != null && !scoutOpt.get().getOrganization().isBlank()) {
                otherUserSubtitle = scoutOpt.get().getOrganization();
            }
        }

        return ConversationResponse.builder()
                .id(c.getId())
                .connectionId(conn.getId())
                .otherUserId(otherUser.getId())
                .otherUserName(otherUser.getName())
                .otherUserUsername(otherUser.getUsername())
                .otherUserRole(otherUser.getRole().name())
                .otherUserPhoto(otherUserPhoto)
                .otherUserSubtitle(otherUserSubtitle)
                .lastMessage(lastMsg != null ? lastMsg.getContent() : null)
                .lastMessageTime(lastMsg != null ? lastMsg.getCreatedAt() : c.getUpdatedAt())
                .unreadCount(unreadCount)
                .updatedAt(c.getUpdatedAt())
                .build();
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

    private void broadcastReadReceipt(Long conversationId, Long readerId) {
        if (messagingTemplate == null) return;
        try {
            messagingTemplate.convertAndSend(
                    "/topic/conversations/" + conversationId + "/read",
                    Map.of("conversationId", conversationId, "readerId", readerId)
            );
        } catch (Exception e) {
            log.warn("Failed to broadcast read receipt for conversation {}: {}", conversationId, e.getMessage());
        }
    }
}
