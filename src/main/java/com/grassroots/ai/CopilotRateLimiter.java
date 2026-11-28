package com.grassroots.ai;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Redis-backed sliding window rate limiter for the copilot endpoint.
 * If Redis is unavailable, rate limiting is silently disabled.
 */
@Component
@Slf4j
public class CopilotRateLimiter {

    private final RedisTemplate<String, Object> redisTemplate;
    private final int requestsPerMinute;

    private static final String KEY_PREFIX = "copilot_rate:";

    @Autowired
    public CopilotRateLimiter(
            @Autowired(required = false) RedisTemplate<String, Object> redisTemplate,
            @Value("${copilot.rate-limit.requests-per-minute:10}") int requestsPerMinute) {
        this.redisTemplate = redisTemplate;
        this.requestsPerMinute = requestsPerMinute;
    }

    /**
     * Check if the user has exceeded their rate limit.
     * @return true if the request is allowed, false if rate-limited.
     */
    public boolean isAllowed(Long userId) {
        if (redisTemplate == null) {
            return true; // No Redis = no rate limiting
        }

        try {
            String key = KEY_PREFIX + userId;
            Long count = redisTemplate.opsForValue().increment(key);

            if (count != null && count == 1) {
                // First request in window — set TTL
                redisTemplate.expire(key, Duration.ofMinutes(1));
            }

            if (count != null && count > requestsPerMinute) {
                log.warn("Copilot rate limit exceeded for userId={}: {}/{} requests/min",
                        userId, count, requestsPerMinute);
                return false;
            }

            return true;

        } catch (Exception e) {
            log.error("Redis rate limiter error, allowing request: {}", e.getMessage());
            return true; // Fail open — don't block users if Redis is down
        }
    }

    /**
     * Get remaining requests for the current window.
     */
    public int getRemainingRequests(Long userId) {
        if (redisTemplate == null) return requestsPerMinute;

        try {
            String key = KEY_PREFIX + userId;
            Object val = redisTemplate.opsForValue().get(key);
            int used = val != null ? Integer.parseInt(val.toString()) : 0;
            return Math.max(0, requestsPerMinute - used);
        } catch (Exception e) {
            return requestsPerMinute;
        }
    }
}
