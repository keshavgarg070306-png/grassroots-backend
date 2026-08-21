package com.grassroots.controller;

import com.grassroots.dto.NotificationResponse;
import com.grassroots.dto.ShortlistRequest;
import com.grassroots.entity.*;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.ShortlistRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.service.ShortlistService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.sql.init.mode=never",
        "spring.jpa.defer-datasource-initialization=false",
        "spring.cache.type=simple"
})
@ActiveProfiles("test")
public class NotificationWebSocketTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ShortlistService shortlistService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private ShortlistRepository shortlistRepository;

    @Autowired
    private com.grassroots.repository.NotificationRepository notificationRepository;

    private User scoutUser;
    private User athleteUser;
    private Athlete athlete;
    private WebSocketStompClient stompClient;

    @BeforeEach
    void setUp() {
        scoutUser = User.builder()
                .name("Jose Scout WebSocket")
                .email("scout.ws@example.com")
                .passwordHash("password")
                .role(Role.SCOUT)
                .build();
        scoutUser = userRepository.save(scoutUser);

        athleteUser = User.builder()
                .name("Jane Athlete WebSocket")
                .email("athlete.ws@example.com")
                .passwordHash("password")
                .role(Role.ATHLETE)
                .build();
        athleteUser = userRepository.save(athleteUser);

        athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Chicago")
                .state("Illinois")
                .build();
        athlete = athleteRepository.save(athlete);

        stompClient = new WebSocketStompClient(new SockJsClient(
                List.of(new WebSocketTransport(new StandardWebSocketClient()))
        ));
        com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
        objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        stompClient.setMessageConverter(converter);
    }

    @AfterEach
    void tearDown() {
        notificationRepository.deleteAll();
        shortlistRepository.deleteAll();
        athleteRepository.deleteAll();
        userRepository.deleteAll();
        SecurityContextHolder.clearContext();
    }

    private void mockAuthentication(String email) {
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(email);
        SecurityContextHolder.setContext(securityContext);
    }

    @Test
    void testNotificationWebSocketPushOnShortlistAdd() throws Exception {
        // Connect to STOMP Endpoint
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleException(StompSession session, org.springframework.messaging.simp.stomp.StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                        System.err.println("DEBUG WS EXCEPTION: " + exception.getMessage());
                        exception.printStackTrace();
                    }
                    @Override
                    public void handleTransportError(StompSession session, Throwable exception) {
                        System.err.println("DEBUG WS TRANSPORT ERROR: " + exception.getMessage());
                        exception.printStackTrace();
                    }
                }
        ).get(5, TimeUnit.SECONDS);

        assertTrue(session.isConnected(), "STOMP session should be connected");

        // Subscribe to notifications for the athlete
        BlockingQueue<NotificationResponse> blockingQueue = new LinkedBlockingDeque<>();
        System.out.println("DEBUG WS SUBSCRIBED TO: /topic/notifications/" + athleteUser.getId());
        session.subscribe("/topic/notifications/" + athleteUser.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return NotificationResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                System.out.println("DEBUG WS RECEIVED PAYLOAD: " + payload);
                blockingQueue.offer((NotificationResponse) payload);
            }
        });

        // Wait a moment for subscription to be processed by WebSocket broker
        Thread.sleep(500);

        // Trigger shortlisting event (this will trigger notification persistence & WS push)
        mockAuthentication("scout.ws@example.com");
        ShortlistRequest request = new ShortlistRequest();
        request.setNote("Solid defensive cover");
        shortlistService.addToShortlist(athlete.getId(), request);

        // Await the push message from WebSocket topic
        NotificationResponse pushedNotification = blockingQueue.poll(5, TimeUnit.SECONDS);

        assertNotNull(pushedNotification, "A notification should be pushed via WebSocket");
        assertEquals("New Scout Interest", pushedNotification.getTitle());
        assertEquals("SHORTLIST", pushedNotification.getType());
        assertFalse(pushedNotification.isRead());
    }
}
