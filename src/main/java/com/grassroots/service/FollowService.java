package com.grassroots.service;

import com.grassroots.dto.FollowUserDTO;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Follow;
import com.grassroots.entity.User;
import com.grassroots.exception.ResourceNotFoundException;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.FollowRepository;
import com.grassroots.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FollowService {

    private final FollowRepository followRepository;
    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;

    @Transactional
    public void follow(Long targetUserId, User currentUser) {
        if (currentUser.getId().equals(targetUserId)) {
            throw new IllegalArgumentException("You cannot follow yourself.");
        }

        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Target user not found: " + targetUserId));

        if (!followRepository.existsByFollowerIdAndFollowingId(currentUser.getId(), targetUserId)) {
            try {
                Follow follow = Follow.builder()
                        .follower(currentUser)
                        .following(targetUser)
                        .build();
                followRepository.save(follow);
                followRepository.flush();
                log.info("User {} is now following User {}", currentUser.getId(), targetUserId);
            } catch (DataIntegrityViolationException e) {
                log.debug("Concurrent follow duplicate ignored for {} -> {}", currentUser.getId(), targetUserId);
            }
        }
    }

    @Transactional
    public void unfollow(Long targetUserId, User currentUser) {
        followRepository.findByFollowerIdAndFollowingId(currentUser.getId(), targetUserId)
                .ifPresent(follow -> {
                    followRepository.delete(follow);
                    followRepository.flush();
                    log.info("User {} unfollowed User {}", currentUser.getId(), targetUserId);
                });
    }

    @Transactional(readOnly = true)
    public boolean isFollowing(Long followerId, Long targetUserId) {
        if (followerId == null || targetUserId == null) return false;
        return followRepository.existsByFollowerIdAndFollowingId(followerId, targetUserId);
    }

    @Transactional(readOnly = true)
    public long getFollowersCount(Long userId) {
        return followRepository.countByFollowingId(userId);
    }

    @Transactional(readOnly = true)
    public long getFollowingCount(Long userId) {
        return followRepository.countByFollowerId(userId);
    }

    @Transactional(readOnly = true)
    public List<FollowUserDTO> getFollowers(Long userId) {
        List<Follow> follows = followRepository.findFollowersByUserId(userId);
        return follows.stream()
                .map(f -> mapToDTO(f.getFollower(), f.getCreatedAt()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<FollowUserDTO> getFollowing(Long userId) {
        List<Follow> follows = followRepository.findFollowingByUserId(userId);
        return follows.stream()
                .map(f -> mapToDTO(f.getFollowing(), f.getCreatedAt()))
                .collect(Collectors.toList());
    }

    private FollowUserDTO mapToDTO(User u, java.time.LocalDateTime followedAt) {
        String photoUrl = null;
        if (u.getRole() == com.grassroots.entity.Role.ATHLETE) {
            Athlete a = athleteRepository.findByUserId(u.getId()).orElse(null);
            if (a != null) photoUrl = a.getPhotoUrl();
        }

        return FollowUserDTO.builder()
                .userId(u.getId())
                .name(u.getName())
                .username(u.getUsername())
                .role(u.getRole().name())
                .photoUrl(photoUrl)
                .followedAt(followedAt)
                .build();
    }
}
