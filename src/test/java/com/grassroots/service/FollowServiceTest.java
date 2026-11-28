package com.grassroots.service;

import com.grassroots.entity.Follow;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.FollowRepository;
import com.grassroots.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FollowServiceTest {

    @Mock
    private FollowRepository followRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AthleteRepository athleteRepository;

    @InjectMocks
    private FollowService followService;

    private User user1;
    private User user2;

    @BeforeEach
    void setUp() {
        user1 = User.builder().id(1L).name("User One").email("u1@radar.com").role(Role.ATHLETE).build();
        user2 = User.builder().id(2L).name("User Two").email("u2@radar.com").role(Role.ATHLETE).build();
    }

    @Test
    void follow_HappyPath_SavesFollow() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));
        when(followRepository.existsByFollowerIdAndFollowingId(1L, 2L)).thenReturn(false);

        followService.follow(2L, user1);

        verify(followRepository).save(any(Follow.class));
    }

    @Test
    void follow_SelfFollow_ThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> followService.follow(1L, user1));
        verify(followRepository, never()).save(any(Follow.class));
    }

    @Test
    void unfollow_ExistingFollow_DeletesFollow() {
        Follow follow = Follow.builder().id(10L).follower(user1).following(user2).build();
        when(followRepository.findByFollowerIdAndFollowingId(1L, 2L)).thenReturn(Optional.of(follow));

        followService.unfollow(2L, user1);

        verify(followRepository).delete(follow);
    }

    @Test
    void getFollowersCount_ReturnsCorrectCount() {
        when(followRepository.countByFollowingId(2L)).thenReturn(42L);

        long count = followService.getFollowersCount(2L);

        assertEquals(42L, count);
    }
}
