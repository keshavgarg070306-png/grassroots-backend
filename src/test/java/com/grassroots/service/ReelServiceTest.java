package com.grassroots.service;

import com.grassroots.dto.ReelResponse;
import com.grassroots.entity.*;
import com.grassroots.repository.InteractionRepository;
import com.grassroots.repository.ReelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ReelServiceTest {

    @Mock
    private ReelRepository reelRepository;

    @Mock
    private InteractionRepository interactionRepository;

    @InjectMocks
    private ReelService reelService;

    private User mockUser;
    private Athlete mockAthlete;
    private Reel mockReel;

    @BeforeEach
    void setUp() {
        mockUser = User.builder()
                .id(1L)
                .name("Jane Athlete")
                .email("jane@example.com")
                .role(Role.ATHLETE)
                .build();

        mockAthlete = Athlete.builder()
                .id(100L)
                .user(mockUser)
                .build();

        mockReel = Reel.builder()
                .id(200L)
                .athlete(mockAthlete)
                .videoUrl("https://res.cloudinary.com/demo/video/upload/sample.mp4")
                .description("Check this out")
                .likesCount(10)
                .sharesCount(2)
                .status(ReelStatus.READY)
                .build();
    }

    @Test
    void getTalentFeed_UnauthenticatedUser_ReturnsFeedWithoutLikesByMe() {
        when(reelRepository.findByStatusOrderByCreatedAtDesc(ReelStatus.READY)).thenReturn(List.of(mockReel));

        List<ReelResponse> response = reelService.getTalentFeed(null);

        assertNotNull(response);
        assertEquals(1, response.size());
        assertFalse(response.get(0).isLikedByMe());
        assertEquals("Jane Athlete", response.get(0).getAthleteName());
        verify(interactionRepository, never()).existsByUserAndReelAndType(any(), any(), any());
    }

    @Test
    void getTalentFeed_AuthenticatedUser_ReturnsFeedWithLikesByMe() {
        when(reelRepository.findByStatusOrderByCreatedAtDesc(ReelStatus.READY)).thenReturn(List.of(mockReel));
        when(interactionRepository.existsByUserAndReelAndType(mockUser, mockReel, InteractionType.LIKE))
                .thenReturn(true);

        List<ReelResponse> response = reelService.getTalentFeed(mockUser);

        assertNotNull(response);
        assertEquals(1, response.size());
        assertTrue(response.get(0).isLikedByMe());
    }

    @Test
    void toggleLike_ReelNotLiked_AddsLike() {
        when(reelRepository.findById(200L)).thenReturn(Optional.of(mockReel));
        when(interactionRepository.findByUserAndReelAndType(mockUser, mockReel, InteractionType.LIKE))
                .thenReturn(Optional.empty());

        reelService.toggleLike(200L, mockUser);

        assertEquals(11, mockReel.getLikesCount());
        verify(interactionRepository).save(any(Interaction.class));
        verify(reelRepository).save(mockReel);
    }

    @Test
    void toggleLike_ReelAlreadyLiked_RemovesLike() {
        when(reelRepository.findById(200L)).thenReturn(Optional.of(mockReel));
        Interaction interaction = Interaction.builder()
                .id(300L)
                .user(mockUser)
                .reel(mockReel)
                .type(InteractionType.LIKE)
                .build();
        when(interactionRepository.findByUserAndReelAndType(mockUser, mockReel, InteractionType.LIKE))
                .thenReturn(Optional.of(interaction));

        reelService.toggleLike(200L, mockUser);

        assertEquals(9, mockReel.getLikesCount());
        verify(interactionRepository).delete(interaction);
        verify(reelRepository).save(mockReel);
    }

    @Test
    void toggleLike_ReelNotFound_ThrowsRuntimeException() {
        when(reelRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> reelService.toggleLike(999L, mockUser));
        verify(interactionRepository, never()).save(any());
        verify(reelRepository, never()).save(any());
    }
}
