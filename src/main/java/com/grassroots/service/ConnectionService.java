package com.grassroots.service;

import com.grassroots.dto.ConnectionResponse;
import com.grassroots.entity.*;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.ConnectionRepository;
import com.grassroots.repository.ConversationRepository;
import com.grassroots.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ConnectionService {

    private final ConnectionRepository connectionRepository;
    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Autowired(required = false)
    private SimpMessagingTemplate messagingTemplate;

    @Autowired(required = false)
    private MessageService messageService;

    @Transactional
    public ConnectionResponse sendRequest(Long athleteUserId, String notes, User scoutUser) {
        if (scoutUser.getId().equals(athleteUserId)) {
            throw new IllegalArgumentException("Cannot send a connection request to yourself");
        }

        User athleteUser = userRepository.findById(athleteUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Athlete not found with ID: " + athleteUserId));

        if (athleteUser.getRole() != Role.ATHLETE) {
            throw new IllegalArgumentException("Target user must be an ATHLETE");
        }

        Optional<Connection> existingOpt = connectionRepository.findByScoutIdAndAthleteId(scoutUser.getId(), athleteUserId);
        if (existingOpt.isPresent()) {
            Connection existing = existingOpt.get();
            if (existing.getStatus() == ConnectionStatus.ACCEPTED) {
                throw new IllegalStateException("Already connected with this athlete");
            }
            if (existing.getStatus() == ConnectionStatus.PENDING) {
                throw new IllegalStateException("A pending connection request already exists");
            }
            // If previously rejected, re-open as PENDING
            existing.setStatus(ConnectionStatus.PENDING);
            existing.setNotes(notes);
            Connection saved = connectionRepository.save(existing);
            sendNotificationToAthlete(athleteUser, scoutUser);
            return toResponse(saved);
        }

        Connection connection = Connection.builder()
                .scout(scoutUser)
                .athlete(athleteUser)
                .status(ConnectionStatus.PENDING)
                .notes(notes)
                .build();

        Connection saved = connectionRepository.save(connection);
        sendNotificationToAthlete(athleteUser, scoutUser);
        return toResponse(saved);
    }

    @Transactional
    public ConnectionResponse respondToRequest(Long connectionId, String action, User athleteUser) {
        Connection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Connection not found with ID: " + connectionId));

        if (!connection.getAthlete().getId().equals(athleteUser.getId())) {
            throw new IllegalArgumentException("You are not authorized to respond to this connection request");
        }

        if (connection.getStatus() != ConnectionStatus.PENDING) {
            throw new IllegalStateException("Connection request has already been " + connection.getStatus());
        }

        if ("ACCEPT".equalsIgnoreCase(action)) {
            connection.setStatus(ConnectionStatus.ACCEPTED);
            Connection saved = connectionRepository.save(connection);

            // Automatically provision conversation for accepted connection
            Conversation conversation = conversationRepository.findByConnectionId(saved.getId())
                    .orElseGet(() -> conversationRepository.save(Conversation.builder().connection(saved).build()));

            if (messagingTemplate != null && messageService != null) {
                try {
                    messagingTemplate.convertAndSend(
                            "/topic/user-messages/" + connection.getScout().getId(),
                            messageService.toConversationResponse(conversation, connection.getScout())
                    );
                    messagingTemplate.convertAndSend(
                            "/topic/user-messages/" + athleteUser.getId(),
                            messageService.toConversationResponse(conversation, athleteUser)
                    );
                } catch (Exception e) {
                    log.warn("Failed to broadcast conversation creation: {}", e.getMessage());
                }
            }

            try {
                notificationService.createNotification(
                        connection.getScout(),
                        "Connection Accepted",
                        athleteUser.getName() + " accepted your connection request. Direct messaging is now unlocked.",
                        "/scout/messages?conversationId=" + conversation.getId(),
                        conversation.getId()
                );
            } catch (Exception e) {
                log.warn("Failed to deliver connection accepted notification: {}", e.getMessage());
            }

            return toResponse(saved, conversation.getId());
        } else if ("REJECT".equalsIgnoreCase(action)) {
            connection.setStatus(ConnectionStatus.REJECTED);
            Connection saved = connectionRepository.save(connection);
            return toResponse(saved);
        } else {
            throw new IllegalArgumentException("Invalid action: '" + action + "'. Must be ACCEPT or REJECT");
        }
    }

    @Transactional(readOnly = true)
    public List<ConnectionResponse> getMyConnections(User user, String statusStr) {
        ConnectionStatus status = null;
        if (statusStr != null && !statusStr.isBlank() && !"ALL".equalsIgnoreCase(statusStr)) {
            try {
                status = ConnectionStatus.valueOf(statusStr.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Invalid status: " + statusStr);
            }
        }

        List<Connection> connections;
        if (user.getRole() == Role.SCOUT) {
            connections = (status == null)
                    ? connectionRepository.findByScoutId(user.getId())
                    : connectionRepository.findByScoutIdAndStatus(user.getId(), status);
        } else {
            connections = (status == null)
                    ? connectionRepository.findByAthleteId(user.getId())
                    : connectionRepository.findByAthleteIdAndStatus(user.getId(), status);
        }

        return connections.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ConnectionResponse getConnectionWithUser(Long targetUserId, User currentUser) {
        Optional<Connection> conn = (currentUser.getRole() == Role.SCOUT)
                ? connectionRepository.findByScoutIdAndAthleteId(currentUser.getId(), targetUserId)
                : connectionRepository.findByScoutIdAndAthleteId(targetUserId, currentUser.getId());

        return conn.map(this::toResponse).orElse(null);
    }

    @Transactional
    public void cancelPendingRequest(Long connectionId, User scoutUser) {
        Connection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Connection not found with ID: " + connectionId));

        if (!connection.getScout().getId().equals(scoutUser.getId()) && scoutUser.getRole() != Role.ADMIN) {
            throw new IllegalArgumentException("You are not authorized to cancel this connection request");
        }
        if (connection.getStatus() != ConnectionStatus.PENDING) {
            throw new IllegalStateException("Only pending connection requests can be cancelled");
        }
        connectionRepository.delete(connection);
    }

    private void sendNotificationToAthlete(User athlete, User scout) {
        try {
            notificationService.createNotification(
                    athlete,
                    "Scout Connection Request",
                    scout.getName() + " sent you a connection request.",
                    "/athlete/scout-network",
                    scout.getId()
            );
        } catch (Exception e) {
            log.warn("Failed to deliver connection request notification: {}", e.getMessage());
        }
    }

    private ConnectionResponse toResponse(Connection c) {
        Long conversationId = null;
        if (c.getStatus() == ConnectionStatus.ACCEPTED) {
            conversationId = conversationRepository.findByConnectionId(c.getId())
                    .map(Conversation::getId)
                    .orElse(null);
        }
        return toResponse(c, conversationId);
    }

    private ConnectionResponse toResponse(Connection c, Long conversationId) {
        return ConnectionResponse.builder()
                .id(c.getId())
                .scoutId(c.getScout().getId())
                .scoutName(c.getScout().getName())
                .scoutUsername(c.getScout().getUsername())
                .athleteId(c.getAthlete().getId())
                .athleteName(c.getAthlete().getName())
                .athleteUsername(c.getAthlete().getUsername())
                .status(c.getStatus().name())
                .notes(c.getNotes())
                .conversationId(conversationId)
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}
