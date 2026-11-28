package com.grassroots.security.oauth2;

import com.grassroots.dto.AuthResponse;
import com.grassroots.dto.OAuth2ExchangeRequest;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.security.JwtUtil;
import com.grassroots.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class GoogleOAuthTest {

    @Mock private UserRepository userRepository;
    @Mock private AthleteRepository athleteRepository;
    @Mock private com.grassroots.repository.ScoutProfileRepository scoutProfileRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private OAuth2ExchangeCodeStore exchangeCodeStore;
    @Mock private JwtUtil jwtUtil;
    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;
    @Mock private Authentication authentication;
    @Mock private OAuth2User oAuth2User;

    @InjectMocks
    private OAuth2AuthenticationSuccessHandler successHandler;

    @InjectMocks
    private OAuth2AuthenticationFailureHandler failureHandler;

    private final String redirectUri = "http://localhost:3000/oauth2/redirect";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(successHandler, "defaultRedirectUri", redirectUri);
        ReflectionTestUtils.setField(failureHandler, "defaultRedirectUri", redirectUri);
        lenient().when(response.encodeRedirectURL(anyString())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("New Google User: creates account with Role.ATHLETE, creates profile, and issues code")
    void onAuthenticationSuccess_NewUser_CreatesAthleteAndRedirectsWithCode() throws Exception {
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn("new.athlete@gmail.com");
        when(oAuth2User.getAttribute("email_verified")).thenReturn(true);
        when(oAuth2User.getAttribute("name")).thenReturn("New Athlete");

        when(userRepository.findByEmail("new.athlete@gmail.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("hashed-random-pw");

        User savedUser = User.builder()
                .id(10L)
                .email("new.athlete@gmail.com")
                .name("New Athlete")
                .role(Role.ATHLETE)
                .emailVerified(true)
                .provider("GOOGLE")
                .build();
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(exchangeCodeStore.issueExchangeCode(eq("new.athlete@gmail.com"), eq("ATHLETE"), eq("New Athlete")))
                .thenReturn("auth-code-12345");

        successHandler.onAuthenticationSuccess(request, response, authentication);

        // Verify account creation
        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("new.athlete@gmail.com", userCaptor.getValue().getEmail());
        assertEquals(Role.ATHLETE, userCaptor.getValue().getRole(), "New Google user must always receive Role.ATHLETE");
        assertEquals("GOOGLE", userCaptor.getValue().getProvider());

        // Verify athlete profile creation
        verify(athleteRepository).save(any(Athlete.class));

        // Verify redirect with exchange code
        verify(response).sendRedirect(contains("code=auth-code-12345"));
    }

    @Test
    @DisplayName("Existing User: links account, verifies email, preserves existing role, never escalates")
    void onAuthenticationSuccess_ExistingScout_PreservesRoleAndLinksGoogle() throws Exception {
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn("senior.scout@club.com");
        when(oAuth2User.getAttribute("email_verified")).thenReturn(true);
        when(oAuth2User.getAttribute("name")).thenReturn("Senior Scout");

        User existingScout = User.builder()
                .id(20L)
                .email("senior.scout@club.com")
                .name("Senior Scout")
                .role(Role.SCOUT)
                .emailVerified(false)
                .provider("LOCAL")
                .build();
        when(userRepository.findByEmail("senior.scout@club.com")).thenReturn(Optional.of(existingScout));
        when(userRepository.save(any(User.class))).thenReturn(existingScout);
        when(exchangeCodeStore.issueExchangeCode(eq("senior.scout@club.com"), eq("SCOUT"), eq("Senior Scout")))
                .thenReturn("code-scout-999");

        successHandler.onAuthenticationSuccess(request, response, authentication);

        // Verify role preserved
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals(Role.SCOUT, captor.getValue().getRole(), "Existing user's role must not be altered");
        assertTrue(captor.getValue().isEmailVerified());
        assertEquals("GOOGLE", captor.getValue().getProvider());

        // Do not create a duplicate athlete profile
        verify(athleteRepository, never()).save(any(Athlete.class));

        verify(response).sendRedirect(contains("code=code-scout-999"));
    }

    @Test
    @DisplayName("Unverified Google Email: rejected and redirected with error")
    void onAuthenticationSuccess_UnverifiedEmail_RedirectsWithError() throws Exception {
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn("unverified@gmail.com");
        when(oAuth2User.getAttribute("email_verified")).thenReturn(false);

        successHandler.onAuthenticationSuccess(request, response, authentication);

        verify(userRepository, never()).save(any(User.class));
        verify(exchangeCodeStore, never()).issueExchangeCode(any(), any(), any());
        verify(response).sendRedirect(contains("error=unverified_email"));
    }

    @Test
    @DisplayName("Missing Email in OAuth: rejected and redirected with error")
    void onAuthenticationSuccess_MissingEmail_RedirectsWithError() throws Exception {
        when(authentication.getPrincipal()).thenReturn(oAuth2User);
        when(oAuth2User.getAttribute("email")).thenReturn(null);

        successHandler.onAuthenticationSuccess(request, response, authentication);

        verify(userRepository, never()).save(any(User.class));
        verify(response).sendRedirect(contains("error=missing_email"));
    }

    @Test
    @DisplayName("OAuth2 Failure Handler: redirects with error and failure message")
    void onAuthenticationFailure_RedirectsWithErrorParam() throws Exception {
        AuthenticationException authEx = new AuthenticationException("Bad OAuth state") {};

        failureHandler.onAuthenticationFailure(request, response, authEx);

        verify(response).sendRedirect(contains("error=oauth_failure"));
        verify(response).sendRedirect(contains("message=Bad"));
    }

    @Test
    @DisplayName("Exchange Code: single-use token issuance and consumption")
    void exchangeCodeStore_SingleUseLifecycle() {
        OAuth2ExchangeCodeStore store = new OAuth2ExchangeCodeStore();
        String code = store.issueExchangeCode("alex@test.com", "ATHLETE", "Alex");

        assertNotNull(code);

        // First consume succeeds
        var record = store.consumeCode(code);
        assertNotNull(record);
        assertEquals("alex@test.com", record.getEmail());
        assertEquals("ATHLETE", record.getRole());
        assertEquals("Alex", record.getName());

        // Second consume fails (single-use protection)
        var secondAttempt = store.consumeCode(code);
        assertNull(secondAttempt, "Exchange code must be single-use only");
    }

    @Test
    @DisplayName("Exchange Endpoint: AuthService exchanges code for JWT AuthResponse")
    void authService_ExchangeOAuth2Code_Success() {
        AuthService authService = new AuthService(
                userRepository, athleteRepository, scoutProfileRepository, passwordEncoder, jwtUtil, null, null, null, null, exchangeCodeStore
        );
        OAuth2ExchangeCodeStore.ExchangeRecord record = new OAuth2ExchangeCodeStore.ExchangeRecord(
                "player@radar.com", "ATHLETE", "Player One", java.time.Instant.now().plusSeconds(60)
        );
        when(exchangeCodeStore.consumeCode("valid-code")).thenReturn(record);
        when(jwtUtil.generateToken("player@radar.com", "ATHLETE")).thenReturn("jwt.token.abc");

        AuthResponse authResponse = authService.exchangeOAuth2Code(new OAuth2ExchangeRequest("valid-code"));

        assertNotNull(authResponse);
        assertEquals("jwt.token.abc", authResponse.getToken());
        assertEquals("player@radar.com", authResponse.getEmail());
        assertEquals("ATHLETE", authResponse.getRole());
    }

    @Test
    @DisplayName("Exchange Endpoint: invalid or consumed code throws IllegalArgumentException")
    void authService_ExchangeOAuth2Code_InvalidCode_ThrowsException() {
        AuthService authService = new AuthService(
                userRepository, athleteRepository, scoutProfileRepository, passwordEncoder, jwtUtil, null, null, null, null, exchangeCodeStore
        );
        when(exchangeCodeStore.consumeCode("invalid-code")).thenReturn(null);

        assertThrows(IllegalArgumentException.class, () ->
                authService.exchangeOAuth2Code(new OAuth2ExchangeRequest("invalid-code")));
    }
}
