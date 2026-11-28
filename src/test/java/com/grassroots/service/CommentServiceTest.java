package com.grassroots.service;

import com.grassroots.dto.CommentDTO;
import com.grassroots.dto.CreateCommentRequest;
import com.grassroots.entity.*;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.PostCommentRepository;
import com.grassroots.repository.ReelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private PostCommentRepository commentRepository;

    @Mock
    private ReelRepository reelRepository;

    @Mock
    private AthleteRepository athleteRepository;

    @InjectMocks
    private CommentService commentService;

    private User athleteUser;
    private User commenterUser;
    private User strangerUser;
    private Athlete athlete;
    private Reel post;

    @BeforeEach
    void setUp() {
        athleteUser = User.builder().id(1L).name("Athlete User").role(Role.ATHLETE).build();
        commenterUser = User.builder().id(2L).name("Commenter").role(Role.ATHLETE).build();
        strangerUser = User.builder().id(3L).name("Stranger").role(Role.ATHLETE).build();

        athlete = Athlete.builder().id(10L).user(athleteUser).sport("Cricket").build();
        post = Reel.builder().id(100L).athlete(athlete).videoUrl("http://video.mp4").commentsCount(0).build();
    }

    @Test
    void addComment_HappyPath_SavesAndIncrementsCount() {
        when(reelRepository.findById(100L)).thenReturn(Optional.of(post));
        when(commentRepository.save(any(PostComment.class))).thenAnswer(inv -> {
            PostComment pc = inv.getArgument(0);
            pc.setId(500L);
            return pc;
        });
        when(commentRepository.countByPostId(100L)).thenReturn(1L);

        CommentDTO dto = commentService.addComment(100L, new CreateCommentRequest("Great shot!"), commenterUser);

        assertNotNull(dto);
        assertEquals("Great shot!", dto.getContent());
        assertEquals(1, post.getCommentsCount());
        verify(commentRepository).save(any(PostComment.class));
        verify(reelRepository).save(post);
    }

    @Test
    void deleteComment_Author_Success() {
        PostComment comment = PostComment.builder().id(500L).post(post).user(commenterUser).content("Nice").build();
        when(commentRepository.findById(500L)).thenReturn(Optional.of(comment));
        when(commentRepository.countByPostId(100L)).thenReturn(0L);

        commentService.deleteComment(500L, commenterUser);

        verify(commentRepository).delete(comment);
    }

    @Test
    void deleteComment_PostOwnerModeration_Success() {
        PostComment comment = PostComment.builder().id(500L).post(post).user(commenterUser).content("Spam").build();
        when(commentRepository.findById(500L)).thenReturn(Optional.of(comment));
        when(commentRepository.countByPostId(100L)).thenReturn(0L);

        // Athlete who owns the post can delete any comment on their post!
        commentService.deleteComment(500L, athleteUser);

        verify(commentRepository).delete(comment);
    }

    @Test
    void deleteComment_Stranger_ThrowsAccessDeniedException() {
        PostComment comment = PostComment.builder().id(500L).post(post).user(commenterUser).content("Comment").build();
        when(commentRepository.findById(500L)).thenReturn(Optional.of(comment));

        assertThrows(AccessDeniedException.class, () -> commentService.deleteComment(500L, strangerUser));
        verify(commentRepository, never()).delete(any(PostComment.class));
    }
}
