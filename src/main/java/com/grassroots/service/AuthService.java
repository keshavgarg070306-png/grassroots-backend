package com.grassroots.service;

import com.grassroots.dto.*;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;
    private final OtpService otpService;
    private final EmailService emailService;
    private final GoogleAuthService googleAuthService;
    private final com.grassroots.security.oauth2.OAuth2ExchangeCodeStore exchangeCodeStore;

    @Value("${scout.registration-secret:}")
    private String scoutRegistrationSecret;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();
        String declaredName = request.getName() != null && !request.getName().isBlank()
                ? request.getName().trim()
                : normalizedEmail.split("@")[0];

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email already exists");
        }

        // Prevent unauthorized privilege escalation to SCOUT
        if (request.getRole() == Role.SCOUT) {
            if (scoutRegistrationSecret == null || scoutRegistrationSecret.isBlank()
                    || !scoutRegistrationSecret.equals(request.getScoutSecret())) {
                throw new IllegalArgumentException(
                        "Registration with SCOUT role requires valid scout authorization secret.");
            }
        }

        User user = User.builder()
                .name(declaredName)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .emailVerified(true)
                .provider("LOCAL")
                .build();
        user = userRepository.save(user);

        if (user.getRole() == Role.ATHLETE) {
            String chosenSport = (request.getSport() != null && !request.getSport().isBlank())
                    ? request.getSport()
                    : "Cricket";

            AgeGroup chosenAge = AgeGroup.U19;
            if (request.getAgeGroup() != null) {
                try {
                    chosenAge = AgeGroup
                            .valueOf(request.getAgeGroup().toUpperCase().replace("-", "_").replace(" ", "_"));
                } catch (Exception ignored) {
                }
            }

            String chosenCity = (request.getCity() != null && !request.getCity().isBlank()) ? request.getCity().trim()
                    : null;
            String chosenState = (request.getState() != null && !request.getState().isBlank())
                    ? request.getState().trim()
                    : null;

            Athlete athlete = Athlete.builder()
                    .user(user)
                    .sport(chosenSport)
                    .ageGroup(chosenAge)
                    .city(chosenCity)
                    .state(chosenState)
                    .bio("")
                    .build();
            athleteRepository.save(athlete);
        }

        String jwtToken = jwtUtil.generateToken(user.getEmail(), user.getRole().name());

        return AuthResponse.builder()
                .token(jwtToken)
                .email(user.getEmail())
                .name(user.getName())
                .role(user.getRole().name())
                .requiresVerification(false)
                .message("Account initialized successfully! Welcome to Grassroots Radar.")
                .build();
    }

    @Transactional
    public AuthResponse verifyOtp(VerifyOtpRequest request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();
        boolean isValid = otpService.verifyOtp(normalizedEmail, request.getOtp());

        if (!isValid) {
            throw new RuntimeException("Invalid or expired 6-digit verification code.");
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new RuntimeException("User not found for email: " + normalizedEmail));

        user.setEmailVerified(true);
        userRepository.save(user);

        String jwtToken = jwtUtil.generateToken(user.getEmail(), user.getRole().name());

        return AuthResponse.builder()
                .token(jwtToken)
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole().name())
                .requiresVerification(false)
                .message("Email successfully verified! Welcome to Grassroots Radar.")
                .build();
    }

    public void resendOtp(ResendOtpRequest request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new RuntimeException("No account found with email: " + normalizedEmail));

        String otp = otpService.generateOtp(user.getEmail());
        emailService.sendOtpEmail(user.getEmail(), otp, user.getName());
    }

    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        normalizedEmail,
                        request.getPassword()));

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new RuntimeException("User not found"));

        String jwtToken = jwtUtil.generateToken(user.getEmail(), user.getRole().name());

        return AuthResponse.builder()
                .token(jwtToken)
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole().name())
                .requiresVerification(false)
                .build();
    }

    public AuthResponse googleLogin(GoogleAuthRequest request) {
        return googleAuthService.authenticateWithGoogle(request);
    }

    public AuthResponse exchangeOAuth2Code(OAuth2ExchangeRequest request) {
        var record = exchangeCodeStore.consumeCode(request.getCode());
        if (record == null) {
            throw new IllegalArgumentException("Invalid, expired, or already consumed OAuth exchange code.");
        }

        String jwtToken = jwtUtil.generateToken(record.getEmail(), record.getRole());

        return AuthResponse.builder()
                .token(jwtToken)
                .email(record.getEmail())
                .name(record.getName())
                .role(record.getRole())
                .requiresVerification(false)
                .message("Google authentication verified. Access granted.")
                .build();
    }
}
