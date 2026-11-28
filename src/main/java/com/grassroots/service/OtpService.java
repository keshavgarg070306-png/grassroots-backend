package com.grassroots.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpService {

    private final StringRedisTemplate redisTemplate;
    private final SecureRandom secureRandom = new SecureRandom();
    
    // In-memory fallback if Redis is unreachable in local dev
    private final Map<String, OtpEntry> inMemoryOtpStore = new ConcurrentHashMap<>();

    private static final Duration OTP_EXPIRATION = Duration.ofMinutes(5);

    private record OtpEntry(String code, long expiresAtMillis) {}

    public String generateOtp(String email) {
        String normalizedEmail = email.toLowerCase().trim();
        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));

        try {
            if (redisTemplate != null && redisTemplate.getConnectionFactory() != null) {
                String key = "otp:" + normalizedEmail;
                redisTemplate.opsForValue().set(key, otp, OTP_EXPIRATION);
            }
        } catch (Exception e) {
            log.warn("Redis unavailable for OTP storage, falling back to memory store: {}", e.getMessage());
        }

        // Store in memory fallback as well
        inMemoryOtpStore.put(normalizedEmail, new OtpEntry(otp, System.currentTimeMillis() + OTP_EXPIRATION.toMillis()));

        log.info("OTP generated for email: {}", normalizedEmail);
        return otp;
    }

    public boolean verifyOtp(String email, String inputOtp) {
        if (inputOtp == null || inputOtp.isBlank()) {
            return false;
        }

        String normalizedEmail = email.toLowerCase().trim();
        String cleanInput = inputOtp.trim();

        // 1. Check Redis first
        try {
            if (redisTemplate != null && redisTemplate.getConnectionFactory() != null) {
                String key = "otp:" + normalizedEmail;
                String storedOtp = redisTemplate.opsForValue().get(key);
                if (storedOtp != null) {
                    if (storedOtp.equals(cleanInput)) {
                        redisTemplate.delete(key);
                        inMemoryOtpStore.remove(normalizedEmail);
                        return true;
                    }
                    return false;
                }
            }
        } catch (Exception e) {
            log.warn("Redis unavailable during OTP verification, falling back to memory store: {}", e.getMessage());
        }

        // 2. Fallback to memory store
        OtpEntry entry = inMemoryOtpStore.get(normalizedEmail);
        if (entry != null) {
            if (System.currentTimeMillis() > entry.expiresAtMillis()) {
                inMemoryOtpStore.remove(normalizedEmail);
                return false;
            }
            if (entry.code().equals(cleanInput)) {
                inMemoryOtpStore.remove(normalizedEmail);
                return true;
            }
        }

        return false;
    }
}
