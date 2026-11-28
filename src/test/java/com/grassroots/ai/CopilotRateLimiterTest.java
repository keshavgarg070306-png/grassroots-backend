package com.grassroots.ai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CopilotRateLimiterTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    private CopilotRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        rateLimiter = new CopilotRateLimiter(redisTemplate, 5);
    }

    @Test
    void testIsAllowed_WhenRedisIsNull_AllowsRequest() {
        CopilotRateLimiter limiterWithoutRedis = new CopilotRateLimiter(null, 5);
        assertTrue(limiterWithoutRedis.isAllowed(1L));
        assertEquals(5, limiterWithoutRedis.getRemainingRequests(1L));
    }

    @Test
    void testIsAllowed_UnderLimit_ReturnsTrue() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("copilot_rate:1")).thenReturn(1L);

        assertTrue(rateLimiter.isAllowed(1L));
        verify(redisTemplate).expire(eq("copilot_rate:1"), any(Duration.class));
    }

    @Test
    void testIsAllowed_OverLimit_ReturnsFalse() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("copilot_rate:1")).thenReturn(6L);

        assertFalse(rateLimiter.isAllowed(1L));
    }

    @Test
    void testIsAllowed_RedisException_FailsOpen() {
        when(redisTemplate.opsForValue()).thenThrow(new RuntimeException("Redis connection refused"));

        assertTrue(rateLimiter.isAllowed(1L));
    }
}
