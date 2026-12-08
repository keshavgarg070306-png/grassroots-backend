package com.grassroots.controller;

import com.grassroots.dto.ConversationResponse;
import com.grassroots.dto.CustomPage;
import com.grassroots.dto.DirectMessageResponse;
import com.grassroots.dto.SendMessageRequest;
import com.grassroots.entity.User;
import com.grassroots.security.CurrentUserResolver;
import com.grassroots.service.MessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Direct Messaging", description = "REST-based direct messaging for accepted scout-athlete connections")
@SecurityRequirement(name = "bearerAuth")
public class MessageController {

    private final MessageService messageService;
    private final CurrentUserResolver currentUserResolver;

    @GetMapping("/conversations")
    @Operation(summary = "Get all active conversations for the authenticated user")
    public ResponseEntity<List<ConversationResponse>> getMyConversations() {
        User currentUser = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(messageService.getMyConversations(currentUser));
    }

    @GetMapping("/conversations/{conversationId}")
    @Operation(summary = "Get paginated messages in a conversation")
    public ResponseEntity<CustomPage<DirectMessageResponse>> getMessages(
            @PathVariable Long conversationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        User currentUser = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(messageService.getMessages(conversationId, page, size, currentUser));
    }

    @PostMapping("/conversations/{conversationId}")
    @Operation(summary = "Send a direct message in an active conversation")
    public ResponseEntity<DirectMessageResponse> sendMessage(
            @PathVariable Long conversationId,
            @RequestBody @Valid SendMessageRequest request
    ) {
        User currentUser = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(messageService.sendMessage(conversationId, request.getContent(), currentUser));
    }

    @PutMapping("/conversations/{conversationId}/read")
    @Operation(summary = "Mark all incoming messages in a conversation as read")
    public ResponseEntity<Void> markConversationAsRead(
            @PathVariable Long conversationId
    ) {
        User currentUser = currentUserResolver.requireCurrentUser();
        messageService.markConversationAsRead(conversationId, currentUser);
        return ResponseEntity.noContent().build();
    }
}
