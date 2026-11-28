package com.grassroots.controller;

import com.grassroots.ai.CopilotRateLimiter;
import com.grassroots.ai.CopilotService;
import com.grassroots.dto.CopilotRequest;
import com.grassroots.dto.CopilotResponse;
import com.grassroots.entity.User;
import com.grassroots.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for the AI Scouting Copilot.
 * Accepts natural-language queries from scouts and returns grounded answers.
 */
@RestController
@RequestMapping("/api/copilot")
@RequiredArgsConstructor
@Slf4j
public class CopilotController {

    private final CopilotService copilotService;
    private final CopilotRateLimiter rateLimiter;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * POST /api/copilot/query
     * Accepts a scout's natural-language question and returns a grounded answer.
     */
    @PostMapping("/query")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CopilotResponse> query(@Valid @RequestBody CopilotRequest request) {
        try {
            // 1. Resolve the current user for rate limiting
            User scout = getCurrentUser();

            // 2. Check rate limit
            if (!rateLimiter.isAllowed(scout.getId())) {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .body(CopilotResponse.builder()
                                .error("Rate limit exceeded. Please wait before sending another query. " +
                                        "Remaining: " + rateLimiter.getRemainingRequests(scout.getId()) + " requests/min.")
                                .build());
            }

            // 3. Execute the copilot query
            CopilotResponse response = copilotService.query(request);

            // 4. Push the response via WebSocket for real-time frontend display
            try {
                messagingTemplate.convertAndSend(
                        "/topic/copilot/" + scout.getId(), response);
            } catch (Exception e) {
                log.debug("WebSocket push failed (client may not be subscribed): {}", e.getMessage());
            }

            // 5. Return the response
            if (response.getError() != null) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
            }

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Copilot controller error: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(CopilotResponse.builder()
                            .error("An unexpected error occurred: " + e.getMessage())
                            .build());
        }
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
    }
}
