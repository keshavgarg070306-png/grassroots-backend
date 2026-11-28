package com.grassroots.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.grassroots.dto.AthleteProfileRequest;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import com.grassroots.entity.Role;
import com.grassroots.entity.User;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class AthleteControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private ObjectMapper objectMapper;

    private User athleteUser;
    private User scoutUser;
    private String athleteToken;
    private String scoutToken;
    private AthleteProfileRequest profileRequest;

    @BeforeEach
    void setUp() {
        athleteRepository.deleteAll();
        userRepository.deleteAll();

        // 1. Create Athlete User
        athleteUser = User.builder()
                .name("Jane Athlete")
                .email("jane@example.com")
                .passwordHash("hashed_password")
                .role(Role.ATHLETE)
                .build();
        userRepository.save(athleteUser);
        athleteToken = jwtUtil.generateToken(athleteUser.getEmail(), athleteUser.getRole().name());

        // 2. Create Scout User
        scoutUser = User.builder()
                .name("Jose Scout")
                .email("scout@example.com")
                .passwordHash("hashed_password")
                .role(Role.SCOUT)
                .build();
        userRepository.save(scoutUser);
        scoutToken = jwtUtil.generateToken(scoutUser.getEmail(), scoutUser.getRole().name());

        // 3. Create Request
        profileRequest = new AthleteProfileRequest();
        profileRequest.setSport("Basketball");
        profileRequest.setAgeGroup(AgeGroup.U17);
        profileRequest.setCity("Chicago");
        profileRequest.setState("Illinois");
        profileRequest.setBio("High scorer");
    }

    @Test
    void createOrUpdateProfile_SuccessForAthlete() throws Exception {
        mockMvc.perform(post("/api/athletes/profile")
                        .header("Authorization", "Bearer " + athleteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profileRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.sport").value("Basketball"))
                .andExpect(jsonPath("$.ageGroup").value("U17"));
    }

    @Test
    void createOrUpdateProfile_ForbiddenForScout() throws Exception {
        mockMvc.perform(post("/api/athletes/profile")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profileRequest)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createOrUpdateProfile_UnauthorizedForUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/athletes/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profileRequest)))
                .andExpect(status().isForbidden()); // Spring Security default behavior when unauthenticated accesses protected path is 403 Forbidden or 401 Unauthorized
    }

    @Test
    void getAthleteById_SuccessPublic() throws Exception {
        Athlete athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Basketball")
                .ageGroup(AgeGroup.U17)
                .city("Chicago")
                .state("Illinois")
                .build();
        athleteRepository.save(athlete);

        mockMvc.perform(get("/api/athletes/" + athlete.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(athlete.getId()))
                .andExpect(jsonPath("$.name").value("Jane Athlete"))
                .andExpect(jsonPath("$.sport").value("Basketball"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void getAthleteById_NotFound_ReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/athletes/9999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getCurrentAthleteProfile_Success() throws Exception {
        Athlete athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Basketball")
                .ageGroup(AgeGroup.U17)
                .city("Chicago")
                .state("Illinois")
                .build();
        athleteRepository.save(athlete);

        mockMvc.perform(get("/api/athletes/me")
                        .header("Authorization", "Bearer " + athleteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(athlete.getId()))
                .andExpect(jsonPath("$.email").value("jane@example.com"));
    }

    @Test
    void getCurrentAthleteProfile_NoProfile_ReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/athletes/me")
                        .header("Authorization", "Bearer " + athleteToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void exportAthleteProfile_Success() throws Exception {
        Athlete athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Basketball")
                .ageGroup(AgeGroup.U17)
                .city("Chicago")
                .state("Illinois")
                .build();
        athleteRepository.save(athlete);

        mockMvc.perform(get("/api/athletes/" + athlete.getId() + "/export")
                        .header("Authorization", "Bearer " + athleteToken))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    String contentType = result.getResponse().getContentType();
                    assertNotNull(contentType);
                    assertTrue(contentType.contains("application/pdf"));
                    byte[] content = result.getResponse().getContentAsByteArray();
                    assertTrue(content.length > 0);
                });
    }
}
