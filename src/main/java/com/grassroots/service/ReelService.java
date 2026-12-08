package com.grassroots.service;

import com.grassroots.dto.ReelResponse;
import com.grassroots.entity.*;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.InteractionRepository;
import com.grassroots.repository.ReelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReelService {

    private final ReelRepository reelRepository;
    private final InteractionRepository interactionRepository;

    @Transactional(readOnly = true)
    public List<ReelResponse> getTalentFeed(User currentUser) {
        List<Reel> reels = reelRepository.findByStatusOrderByCreatedAtDesc(ReelStatus.READY);
        if (reels.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> likedReelIds = Collections.emptySet();
        if (currentUser != null) {
            likedReelIds = interactionRepository.findLikedReelIdsByUserAndReels(currentUser.getId(), reels);
        }

        final Set<Long> finalLikedReelIds = likedReelIds;
        return reels.stream()
                .map(reel -> mapToResponse(reel, finalLikedReelIds.contains(reel.getId())))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ReelResponse> getAthleteReels(Long athleteId, User currentUser) {
        List<Reel> reels = reelRepository.findByAthleteIdOrderByCreatedAtDesc(athleteId);
        if (reels.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> likedReelIds = Collections.emptySet();
        if (currentUser != null) {
            likedReelIds = interactionRepository.findLikedReelIdsByUserAndReels(currentUser.getId(), reels);
        }

        final Set<Long> finalLikedReelIds = likedReelIds;
        return reels.stream()
                .map(reel -> mapToResponse(reel, finalLikedReelIds.contains(reel.getId())))
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteReel(Long reelId, User currentUser) {
        Reel reel = reelRepository.findById(reelId)
                .orElseThrow(() -> new ResourceNotFoundException("Post not found with id: " + reelId));

        if (currentUser == null) {
            throw new org.springframework.security.access.AccessDeniedException("Authentication required to delete posts.");
        }

        boolean isAuthor = reel.getAthlete() != null 
                && reel.getAthlete().getUser() != null 
                && reel.getAthlete().getUser().getId().equals(currentUser.getId());

        boolean isAdmin = currentUser.getRole() == Role.ADMIN;

        if (!isAuthor && !isAdmin) {
            throw new org.springframework.security.access.AccessDeniedException("You are not authorized to delete another user's post.");
        }

        reelRepository.delete(reel);
        log.info("Post {} successfully deleted by user {}", reelId, currentUser.getId());
    }

    @Transactional
    public void toggleLike(Long reelId, User user) {
        Reel reel = reelRepository.findById(reelId)
                .orElseThrow(() -> new ResourceNotFoundException("Reel not found: " + reelId));

        var existing = interactionRepository.findByUserAndReelAndType(user, reel, InteractionType.LIKE);
        if (existing.isPresent()) {
            interactionRepository.delete(existing.get());
        } else {
            try {
                Interaction interaction = Interaction.builder()
                        .user(user)
                        .reel(reel)
                        .type(InteractionType.LIKE)
                        .build();
                interactionRepository.save(interaction);
            } catch (DataIntegrityViolationException e) {
                log.debug("Concurrent like detected for user {} on reel {}", user.getId(), reelId);
            }
        }
        interactionRepository.flush();
        reelRepository.syncLikesCount(reelId);
    }

    @Transactional
    public void likeReel(Long reelId, User user) {
        Reel reel = reelRepository.findById(reelId)
                .orElseThrow(() -> new ResourceNotFoundException("Reel not found: " + reelId));

        if (!interactionRepository.existsByUserAndReelAndType(user, reel, InteractionType.LIKE)) {
            try {
                Interaction interaction = Interaction.builder()
                        .user(user)
                        .reel(reel)
                        .type(InteractionType.LIKE)
                        .build();
                interactionRepository.save(interaction);
                interactionRepository.flush();
            } catch (DataIntegrityViolationException ignored) {}
        }
        reelRepository.syncLikesCount(reelId);
    }

    @Transactional
    public void unlikeReel(Long reelId, User user) {
        Reel reel = reelRepository.findById(reelId)
                .orElseThrow(() -> new ResourceNotFoundException("Reel not found: " + reelId));

        interactionRepository.findByUserAndReelAndType(user, reel, InteractionType.LIKE)
                .ifPresent(interaction -> {
                    interactionRepository.delete(interaction);
                    interactionRepository.flush();
                });
        reelRepository.syncLikesCount(reelId);
    }

    private ReelResponse mapToResponse(Reel reel, boolean isLiked) {
        Athlete athlete = reel.getAthlete();
        User user = athlete != null ? athlete.getUser() : null;
        String resolvedLocation = reel.getLocation();
        if ((resolvedLocation == null || resolvedLocation.isBlank()) && athlete != null) {
            resolvedLocation = (athlete.getCity() != null ? athlete.getCity() : "") 
                    + (athlete.getState() != null ? (athlete.getCity() != null ? ", " : "") + athlete.getState() : "");
        }

        return ReelResponse.builder()
                .id(reel.getId())
                .athleteId(athlete != null ? athlete.getId() : null)
                .athleteUserId(user != null ? user.getId() : null)
                .athleteName(user != null ? user.getName() : "Athlete")
                .athleteUsername(user != null ? user.getUsername() : null)
                .sport(athlete != null && athlete.getSport() != null ? athlete.getSport() : "Cricket")
                .city(athlete != null ? athlete.getCity() : null)
                .state(athlete != null ? athlete.getState() : null)
                .location(resolvedLocation)
                .photoUrl(athlete != null ? athlete.getPhotoUrl() : null)
                .videoUrl(reel.getVideoUrl())
                .mediaType(reel.getMediaType() != null ? reel.getMediaType() : "VIDEO")
                .thumbnailUrl(reel.getThumbnailUrl())
                .description(reel.getDescription())
                .aiMetadata(reel.getAiMetadata())
                .likesCount(reel.getLikesCount() != null ? reel.getLikesCount() : 0)
                .commentsCount(reel.getCommentsCount() != null ? reel.getCommentsCount() : 0)
                .sharesCount(reel.getSharesCount() != null ? reel.getSharesCount() : 0)
                .isLikedByMe(isLiked)
                .createdAt(reel.getCreatedAt())
                .build();
    }
}
