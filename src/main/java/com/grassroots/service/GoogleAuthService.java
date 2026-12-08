package com.grassroots.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.grassroots.dto.AuthResponse;
import com.grassroots.dto.GoogleAuthRequest;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class GoogleAuthService {

    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Value("${google.client-id:}")
    private String googleClientId;

    public AuthResponse authenticateWithGoogle(GoogleAuthRequest request) {
        if (request == null || request.getIdToken() == null || request.getIdToken().isBlank()) {
            throw new IllegalArgumentException("Google ID Token is required for secure authentication.");
        }

        String email = null;
        String name = null;

        try {
            GoogleIdTokenVerifier.Builder verifierBuilder = new GoogleIdTokenVerifier.Builder(
                    new NetHttpTransport(),
                    GsonFactory.getDefaultInstance()
            );

            if (googleClientId != null && !googleClientId.isBlank()) {
                verifierBuilder.setAudience(Collections.singletonList(googleClientId));
            }

            GoogleIdTokenVerifier verifier = verifierBuilder.build();
            GoogleIdToken idToken = verifier.verify(request.getIdToken());

            if (idToken != null) {
                GoogleIdToken.Payload payload = idToken.getPayload();
                if (Boolean.FALSE.equals(payload.getEmailVerified())) {
                    throw new IllegalArgumentException("Google account email is not verified.");
                }
                email = payload.getEmail().toLowerCase().trim();
                name = (String) payload.get("name");
            } else {
                // If audience didn't match or token is mock in testing
                log.warn("Google ID Token verification failed by official verifier");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Google ID Token verification failed: {}", e.getMessage());
        }

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Invalid or unverifiable Google ID Token.");
        }

        if (name == null || name.isBlank()) {
            name = email.split("@")[0];
        }

        final String finalEmail = email;
        final String finalName = name;

        // Account linking: find existing user or register new user
        User user = userRepository.findByEmail(finalEmail).map(existing -> {
            if (!existing.isEmailVerified()) {
                existing.setEmailVerified(true);
            }
            if (!"GOOGLE".equalsIgnoreCase(existing.getProvider())) {
                existing.setProvider("GOOGLE");
            }
            return userRepository.save(existing);
        }).orElseGet(() -> {
            String usernameCandidate = finalEmail.split("@")[0].replaceAll("[^a-zA-Z0-9_]", "").toLowerCase();
            if (usernameCandidate.length() < 3) usernameCandidate = "user_" + usernameCandidate;
            if (usernameCandidate.length() > 25) usernameCandidate = usernameCandidate.substring(0, 25);
            String uniqueUsername = usernameCandidate;
            int counter = 1;
            while (userRepository.existsByUsername(uniqueUsername)) {
                uniqueUsername = usernameCandidate + (counter++);
            }

            // New user registration: SAFE default Role.ATHLETE (NEVER privileged SCOUT)
            User newUser = User.builder()
                    .email(finalEmail)
                    .name(finalName)
                    .username(uniqueUsername)
                    .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                    .role(Role.ATHLETE)
                    .emailVerified(true)
                    .provider("GOOGLE")
                    .build();
            User saved = userRepository.save(newUser);

            Athlete athlete = Athlete.builder()
                    .user(saved)
                    .sport("Cricket")
                    .ageGroup(AgeGroup.U19)
                    .bio("")
                    .build();
            athleteRepository.save(athlete);

            log.info("Successfully registered genuine user via Google: {}", finalEmail);
            return saved;
        });

        String token = jwtUtil.generateToken(user.getEmail(), user.getRole().name());

        return AuthResponse.builder()
                .id(user.getId())
                .token(token)
                .name(user.getName())
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole().name())
                .requiresVerification(false)
                .message("Google authentication verified. Access granted.")
                .build();
    }
}
