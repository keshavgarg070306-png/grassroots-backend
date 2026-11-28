package com.grassroots.controller;

import com.grassroots.dto.CommentDTO;
import com.grassroots.dto.CreateCommentRequest;
import com.grassroots.entity.User;
import com.grassroots.repository.UserRepository;
import com.grassroots.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Comments", description = "Post comments and moderation")
@SecurityRequirement(name = "bearerAuth")
public class CommentController {

    private final CommentService commentService;
    private final UserRepository userRepository;

    @GetMapping("/api/reels/{postId}/comments")
    @Operation(summary = "Get paginated comments for a post")
    public ResponseEntity<Page<CommentDTO>> getComments(
            @PathVariable Long postId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        User currentUser = getCurrentUser();
        return ResponseEntity.ok(commentService.getComments(postId, pageable, currentUser));
    }

    @PostMapping("/api/reels/{postId}/comments")
    @Operation(summary = "Add a comment to a post")
    public ResponseEntity<CommentDTO> addComment(
            @PathVariable Long postId,
            @Valid @RequestBody CreateCommentRequest request
    ) {
        User currentUser = getCurrentUser();
        if (currentUser == null) return ResponseEntity.status(401).build();
        return ResponseEntity.ok(commentService.addComment(postId, request, currentUser));
    }

    @DeleteMapping("/api/comments/{commentId}")
    @Operation(summary = "Delete comment (Comment author or post owner moderation)")
    public ResponseEntity<Void> deleteComment(@PathVariable Long commentId) {
        User currentUser = getCurrentUser();
        if (currentUser == null) return ResponseEntity.status(401).build();
        commentService.deleteComment(commentId, currentUser);
        return ResponseEntity.noContent().build();
    }

    private User getCurrentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).orElse(null);
    }
}
