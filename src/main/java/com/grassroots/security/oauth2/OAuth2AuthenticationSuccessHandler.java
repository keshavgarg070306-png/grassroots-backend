package com.grassroots.security.oauth2;

import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final AthleteRepository athleteRepository;
    private final PasswordEncoder passwordEncoder;
    private final OAuth2ExchangeCodeStore exchangeCodeStore;

    @Value("${app.oauth2.authorized-redirect-uri:http://localhost:3000/oauth2/redirect}")
    private String defaultRedirectUri;

    @Override
    @Transactional
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        OAuth2User oAuth2User = (OAuth2User) authentication.getPrincipal();

        String rawEmail = oAuth2User.getAttribute("email");
        if (rawEmail == null || rawEmail.isBlank()) {
            log.error("Google OAuth login rejected: No email found in OAuth2 attributes");
            getRedirectStrategy().sendRedirect(request, response, buildErrorRedirect("missing_email"));
            return;
        }

        // Require verified Google email
        Boolean emailVerified = oAuth2User.getAttribute("email_verified");
        if (Boolean.FALSE.equals(emailVerified)) {
            log.warn("Google OAuth login rejected: Google email is not verified: {}", rawEmail);
            getRedirectStrategy().sendRedirect(request, response, buildErrorRedirect("unverified_email"));
            return;
        }

        String normalizedEmail = rawEmail.toLowerCase().trim();

        // Extract name
        String name = oAuth2User.getAttribute("name");
        if (name == null || name.isBlank()) {
            String given = oAuth2User.getAttribute("given_name");
            String family = oAuth2User.getAttribute("family_name");
            if (given != null && !given.isBlank()) {
                name = given + (family != null ? " " + family : "");
            } else {
                name = normalizedEmail.split("@")[0];
            }
        }
        final String finalName = name != null ? name.trim() : "Athlete";

        // Find or create account
        User user = userRepository.findByEmail(normalizedEmail).map(existing -> {
            // Account Linking: Link Google provider, mark verified, and PRESERVE existing role (never elevate/demote)
            if (!existing.isEmailVerified()) {
                existing.setEmailVerified(true);
            }
            if (!"GOOGLE".equalsIgnoreCase(existing.getProvider())) {
                existing.setProvider("GOOGLE");
            }
            return userRepository.save(existing);
        }).orElseGet(() -> {
            // New user registration via Google: Assign SAFE default role Role.ATHLETE (NEVER SCOUT)
            User newUser = User.builder()
                    .email(normalizedEmail)
                    .name(finalName)
                    .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                    .role(Role.ATHLETE)
                    .emailVerified(true)
                    .provider("GOOGLE")
                    .build();
            User savedUser = userRepository.save(newUser);

            Athlete athlete = Athlete.builder()
                    .user(savedUser)
                    .sport("Cricket")
                    .ageGroup(AgeGroup.U19)
                    .bio("")
                    .build();
            athleteRepository.save(athlete);

            log.info("Registered new user via Google OAuth: {}", normalizedEmail);
            return savedUser;
        });

        // Issue short-lived, single-use exchange code (avoids exposing JWT in URL parameters)
        String exchangeCode = exchangeCodeStore.issueExchangeCode(user.getEmail(), user.getRole().name(), user.getName());

        String targetUrl = UriComponentsBuilder.fromUriString(defaultRedirectUri)
                .queryParam("code", exchangeCode)
                .build().toUriString();

        clearAuthenticationAttributes(request);
        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }

    private String buildErrorRedirect(String errorCode) {
        return UriComponentsBuilder.fromUriString(defaultRedirectUri)
                .queryParam("error", errorCode)
                .build().toUriString();
    }
}
