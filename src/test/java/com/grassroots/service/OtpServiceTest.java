package com.grassroots.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    private OtpService otpService;

    @BeforeEach
    void setUp() {
        otpService = new OtpService(redisTemplate);
    }

    @Test
    @DisplayName("generateOtp should create a 6-digit numeric string")
    void testGenerateOtpFormat() {
        String email = "athlete@example.com";
        String otp = otpService.generateOtp(email);

        assertNotNull(otp);
        assertEquals(6, otp.length());
        assertTrue(otp.matches("\\d{6}"));
    }

    @Test
    @DisplayName("verifyOtp should validate matching OTP and invalidate it on success")
    void testVerifyOtpSuccessAndSingleUse() {
        String email = "scout@example.com";
        String otp = otpService.generateOtp(email);

        // First verification should pass
        boolean verified = otpService.verifyOtp(email, otp);
        assertTrue(verified);

        // Second verification should fail (single-use)
        boolean secondAttempt = otpService.verifyOtp(email, otp);
        assertFalse(secondAttempt);
    }

    @Test
    @DisplayName("verifyOtp should reject incorrect OTP")
    void testVerifyOtpMismatch() {
        String email = "test@example.com";
        otpService.generateOtp(email);

        boolean verified = otpService.verifyOtp(email, "999999");
        assertFalse(verified);
    }
}
