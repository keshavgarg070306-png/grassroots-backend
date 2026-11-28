package com.grassroots.service;

import com.grassroots.dto.CommentDTO;
import com.grassroots.dto.CreateCommentRequest;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.PostComment;
import com.grassroots.entity.Reel;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.PostCommentRepository;
import com.grassroots.repository.ReelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommentService {

    private final PostCommentRepository commentRepository;
    private final ReelRepository reelRepository;
    private final AthleteRepository athleteRepository;

    @Transactional
    public CommentDTO addComment(Long postId, CreateCommentRequest request, User user) {
        Reel post = reelRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post not found with id: " + postId));

        PostComment comment = PostComment.builder()
                .post(post)
                .user(user)
                .content(request.getContent().trim())
                .build();
        comment = commentRepository.save(comment);

        long count = commentRepository.countByPostId(postId);
        post.setCommentsCount((int) count);
        reelRepository.save(post);

        log.info("User {} added comment on post {}", user.getId(), postId);
        return mapToDTO(comment, user);
    }

    @Transactional(readOnly = true)
    public Page<CommentDTO> getComments(Long postId, Pageable pageable, User currentUser) {
        if (!reelRepository.existsById(postId)) {
            throw new ResourceNotFoundException("Post not found with id: " + postId);
        }

        Page<PostComment> comments = commentRepository.findByPostIdOrderByCreatedAtDesc(postId, pageable);
        return comments.map(c -> mapToDTO(c, currentUser));
    }

    @Transactional
    public void deleteComment(Long commentId, User currentUser) {
        PostComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found with id: " + commentId));

        Reel post = comment.getPost();
        boolean isCommentAuthor = comment.getUser().getId().equals(currentUser.getId());
        boolean isPostAuthor = post.getAthlete() != null 
                && post.getAthlete().getUser() != null 
                && post.getAthlete().getUser().getId().equals(currentUser.getId());
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;

        if (!isCommentAuthor && !isPostAuthor && !isAdmin) {
            throw new AccessDeniedException("You are not authorized to delete this comment.");
        }

        commentRepository.delete(comment);

        long count = commentRepository.countByPostId(post.getId());
        post.setCommentsCount((int) count);
        reelRepository.save(post);

        log.info("Comment {} deleted by user {}", commentId, currentUser.getId());
    }

    private CommentDTO mapToDTO(PostComment c, User currentUser) {
        User author = c.getUser();
        String photoUrl = null;
        if (author.getRole() == Role.ATHLETE) {
            Athlete a = athleteRepository.findByUserId(author.getId()).orElse(null);
            if (a != null) photoUrl = a.getPhotoUrl();
        }

        boolean isMyComment = currentUser != null && author.getId().equals(currentUser.getId());

        return CommentDTO.builder()
                .id(c.getId())
                .postId(c.getPost().getId())
                .userId(author.getId())
                .userName(author.getName())
                .userUsername(author.getUsername())
                .userRole(author.getRole().name())
                .userPhotoUrl(photoUrl)
                .content(c.getContent())
                .isMyComment(isMyComment)
                .createdAt(c.getCreatedAt())
                .build();
    }
}
