package com.grassroots.service;

import com.grassroots.dto.DirectMessageResponse;
import com.grassroots.entity.*;
import com.grassroots.repository.ConversationRepository;
import com.grassroots.repository.DirectMessageRepository;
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
class MessageServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private DirectMessageRepository directMessageRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private MessageService messageService;

    private User scout;
    private User athlete;
    private Connection acceptedConnection;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        scout = User.builder().id(1L).name("Bob").username("bob").role(Role.SCOUT).build();
        athlete = User.builder().id(2L).name("Alice").username("alice").role(Role.ATHLETE).build();

        acceptedConnection = Connection.builder()
                .id(10L)
                .scout(scout)
                .athlete(athlete)
                .status(ConnectionStatus.ACCEPTED)
                .build();

        conversation = Conversation.builder()
                .id(100L)
                .connection(acceptedConnection)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void sendMessage_HappyPath_AcceptedConnectionAllowsMessage() {
        when(conversationRepository.findById(100L)).thenReturn(Optional.of(conversation));
        DirectMessage msg = DirectMessage.builder()
                .id(500L)
                .conversation(conversation)
                .sender(scout)
                .content("Hello Alice, welcome to the academy network!")
                .isRead(false)
                .createdAt(LocalDateTime.now())
                .build();
        when(directMessageRepository.save(any(DirectMessage.class))).thenReturn(msg);

        DirectMessageResponse response = messageService.sendMessage(100L, "Hello Alice, welcome to the academy network!", scout);

        assertNotNull(response);
        assertEquals("Hello Alice, welcome to the academy network!", response.getContent());
        assertEquals("Bob", response.getSenderName());
        verify(directMessageRepository).save(any(DirectMessage.class));
    }

    @Test
    void sendMessage_PendingConnection_ThrowsIllegalStateException() {
        acceptedConnection.setStatus(ConnectionStatus.PENDING);
        when(conversationRepository.findById(100L)).thenReturn(Optional.of(conversation));

        assertThrows(IllegalStateException.class, () ->
                messageService.sendMessage(100L, "Hello", scout));
    }

    @Test
    void sendMessage_NonParticipant_ThrowsIllegalArgumentException() {
        User outsider = User.builder().id(999L).role(Role.SCOUT).build();
        when(conversationRepository.findById(100L)).thenReturn(Optional.of(conversation));

        assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(100L, "Hello", outsider));
    }

    @Test
    void sendMessage_BlankContent_ThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                messageService.sendMessage(100L, "   ", scout));
    }

    @Test
    void markConversationAsRead_MarksUnreadIncomingMessages() {
        DirectMessage unreadFromScout = DirectMessage.builder()
                .id(501L)
                .conversation(conversation)
                .sender(scout)
                .content("Checking in")
                .isRead(false)
                .createdAt(LocalDateTime.now())
                .build();
        when(conversationRepository.findById(100L)).thenReturn(Optional.of(conversation));
        when(directMessageRepository.findByConversationId(eq(100L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(unreadFromScout)));

        messageService.markConversationAsRead(100L, athlete);

        assertTrue(unreadFromScout.isRead());
        verify(directMessageRepository).save(unreadFromScout);
    }
}
