package com.grassroots.service;

import com.grassroots.dto.ConnectionResponse;
import com.grassroots.entity.*;
import com.grassroots.repository.ConnectionRepository;
import com.grassroots.repository.ConversationRepository;
import com.grassroots.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConnectionServiceTest {

    @Mock
    private ConnectionRepository connectionRepository;

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private ConnectionService connectionService;

    private User scout;
    private User athlete;
    private Connection pendingConnection;

    @BeforeEach
    void setUp() {
        scout = User.builder()
                .id(1L)
                .name("Senior Scout")
                .username("scout_bob")
                .role(Role.SCOUT)
                .build();

        athlete = User.builder()
                .id(2L)
                .name("Alex Runner")
                .username("alex_run")
                .role(Role.ATHLETE)
                .build();

        pendingConnection = Connection.builder()
                .id(10L)
                .scout(scout)
                .athlete(athlete)
                .status(ConnectionStatus.PENDING)
                .notes("Interested in scouting you")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void sendRequest_HappyPath_CreatesPendingConnection() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(athlete));
        when(connectionRepository.findByScoutIdAndAthleteId(1L, 2L)).thenReturn(Optional.empty());
        when(connectionRepository.save(any(Connection.class))).thenReturn(pendingConnection);

        ConnectionResponse response = connectionService.sendRequest(2L, "Interested in scouting you", scout);

        assertNotNull(response);
        assertEquals("PENDING", response.getStatus());
        assertEquals("Senior Scout", response.getScoutName());
        assertEquals("Alex Runner", response.getAthleteName());
        verify(connectionRepository).save(any(Connection.class));
    }

    @Test
    void sendRequest_SelfRequest_ThrowsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () ->
                connectionService.sendRequest(1L, "notes", scout));
    }

    @Test
    void respondToRequest_Accept_UnlocksConversation() {
        when(connectionRepository.findById(10L)).thenReturn(Optional.of(pendingConnection));
        when(connectionRepository.save(any(Connection.class))).thenReturn(pendingConnection);
        Conversation convo = Conversation.builder().id(99L).connection(pendingConnection).build();
        when(conversationRepository.findByConnectionId(10L)).thenReturn(Optional.of(convo));

        ConnectionResponse response = connectionService.respondToRequest(10L, "ACCEPT", athlete);

        assertNotNull(response);
        assertEquals(ConnectionStatus.ACCEPTED, pendingConnection.getStatus());
        assertEquals(99L, response.getConversationId());
        verify(connectionRepository).save(pendingConnection);
    }

    @Test
    void respondToRequest_UnauthorizedUser_ThrowsIllegalArgument() {
        User anotherUser = User.builder().id(999L).role(Role.ATHLETE).build();
        when(connectionRepository.findById(10L)).thenReturn(Optional.of(pendingConnection));

        assertThrows(IllegalArgumentException.class, () ->
                connectionService.respondToRequest(10L, "ACCEPT", anotherUser));
    }
}
