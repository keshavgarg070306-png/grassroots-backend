package com.grassroots.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.grassroots.dto.LoginRequest;
import com.grassroots.dto.RegisterRequest;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class AuthControllerIntegrationTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private ObjectMapper objectMapper;

        private RegisterRequest registerRequest;
        private LoginRequest loginRequest;

        @BeforeEach
        void setUp() {
                userRepository.deleteAll();

                registerRequest = new RegisterRequest();
                registerRequest.setName("Jane Doe");
                registerRequest.setEmail("jane.doe@example.com");
                registerRequest.setPassword("password123");
                registerRequest.setRole(Role.ATHLETE);

                loginRequest = new LoginRequest();
                loginRequest.setEmail("jane.doe@example.com");
                loginRequest.setPassword("password123");
        }

        @Test
        void register_Success_ReturnsToken() throws Exception {
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(registerRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.token", notNullValue()))
                                .andExpect(jsonPath("$.name").value("Jane Doe"))
                                .andExpect(jsonPath("$.role").value("ATHLETE"));
        }

        @Test
        void register_DuplicateEmail_ReturnsInternalServerError() throws Exception {
                // Save user first
                User user = User.builder()
                                .name("Jane Doe")
                                .email("jane.doe@example.com")
                                .passwordHash(passwordEncoder.encode("password123"))
                                .role(Role.ATHLETE)
                                .build();
                userRepository.save(user);

                // Attempt to register again
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(registerRequest)))
                                .andExpect(status().isBadRequest());
        }

        @Test
        void register_InvalidEmail_ReturnsBadRequest() throws Exception {
                registerRequest.setEmail("invalid-email");

                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(registerRequest)))
                                .andExpect(status().isBadRequest());
        }

        @Test
        void login_Success_ReturnsToken() throws Exception {
                User user = User.builder()
                                .name("Jane Doe")
                                .email("jane.doe@example.com")
                                .passwordHash(passwordEncoder.encode("password123"))
                                .role(Role.ATHLETE)
                                .build();
                userRepository.save(user);

                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.token", notNullValue()))
                                .andExpect(jsonPath("$.name").value("Jane Doe"))
                                .andExpect(jsonPath("$.role").value("ATHLETE"));
        }

        @Test
        void login_InvalidCredentials_ReturnsUnauthorized() throws Exception {
                User user = User.builder()
                                .name("Jane Doe")
                                .email("jane.doe@example.com")
                                .passwordHash(passwordEncoder.encode("password123"))
                                .role(Role.ATHLETE)
                                .build();
                userRepository.save(user);

                loginRequest.setPassword("wrong_password");

                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(loginRequest)))
                                .andExpect(status().isUnauthorized());
        }
}
