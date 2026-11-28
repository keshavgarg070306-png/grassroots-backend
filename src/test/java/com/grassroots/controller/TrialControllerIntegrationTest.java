package com.grassroots.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.grassroots.dto.CancelTrialRequest;
import com.grassroots.dto.CreateTrialRequest;
import com.grassroots.dto.RescheduleTrialRequest;
import com.grassroots.entity.*;
import com.grassroots.repository.AthleteRepository;
import com.grassroots.repository.PipelineEntryRepository;
import com.grassroots.repository.TrialRepository;
import com.grassroots.repository.UserRepository;
import com.grassroots.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class TrialControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private TrialRepository trialRepository;

    @Autowired
    private PipelineEntryRepository pipelineEntryRepository;

    @Autowired
    private JwtUtil jwtUtil;

    private User scoutUser;
    private User otherScoutUser;
    private User athleteUser;
    private User otherAthleteUser;
    private Athlete athlete;
    private Athlete otherAthlete;

    private String scoutToken;
    private String otherScoutToken;
    private String athleteToken;
    private String otherAthleteToken;

    @BeforeEach
    void setUp() {
        trialRepository.deleteAll();
        pipelineEntryRepository.deleteAll();
        athleteRepository.deleteAll();
        userRepository.deleteAll();

        scoutUser = userRepository.save(User.builder()
                .name("Scout Jose")
                .email("scout.jose@radar.com")
                .passwordHash("hashed")
                .role(Role.SCOUT)
                .emailVerified(true)
                .provider("LOCAL")
                .build());
        scoutToken = jwtUtil.generateToken(scoutUser.getEmail(), scoutUser.getRole().name());

        otherScoutUser = userRepository.save(User.builder()
                .name("Scout Pep")
                .email("scout.pep@radar.com")
                .passwordHash("hashed")
                .role(Role.SCOUT)
                .emailVerified(true)
                .provider("LOCAL")
                .build());
        otherScoutToken = jwtUtil.generateToken(otherScoutUser.getEmail(), otherScoutUser.getRole().name());

        athleteUser = userRepository.save(User.builder()
                .name("Arjun Player")
                .email("arjun@radar.com")
                .passwordHash("hashed")
                .role(Role.ATHLETE)
                .emailVerified(true)
                .provider("LOCAL")
                .build());
        athleteToken = jwtUtil.generateToken(athleteUser.getEmail(), athleteUser.getRole().name());

        athlete = athleteRepository.save(Athlete.builder()
                .user(athleteUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Mumbai")
                .state("Maharashtra")
                .bio("Fast winger")
                .build());

        otherAthleteUser = userRepository.save(User.builder()
                .name("Rohan Other")
                .email("rohan@radar.com")
                .passwordHash("hashed")
                .role(Role.ATHLETE)
                .emailVerified(true)
                .provider("LOCAL")
                .build());
        otherAthleteToken = jwtUtil.generateToken(otherAthleteUser.getEmail(), otherAthleteUser.getRole().name());

        otherAthlete = athleteRepository.save(Athlete.builder()
                .user(otherAthleteUser)
                .sport("Cricket")
                .ageGroup(AgeGroup.U19)
                .city("Delhi")
                .state("Delhi")
                .build());
    }

    @Test
    @DisplayName("POST /api/trials - Scout creates trial returns 201 Created")
    void createTrial_ScoutRole_Returns201Created() throws Exception {
        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(athlete.getId())
                .scheduledTime(LocalDateTime.now().plusDays(5))
                .location("Cooperage Ground, Mumbai")
                .notes("Bring boots")
                .build();

        mockMvc.perform(post("/api/trials")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.location", is("Cooperage Ground, Mumbai")))
                .andExpect(jsonPath("$.athleteName", is("Arjun Player")))
                .andExpect(jsonPath("$.pipelineEntryId").exists());
    }

    @Test
    @DisplayName("POST /api/trials - Athlete role receives 403 Forbidden")
    void createTrial_AthleteRole_Returns403Forbidden() throws Exception {
        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(athlete.getId())
                .scheduledTime(LocalDateTime.now().plusDays(5))
                .location("Cooperage Ground, Mumbai")
                .build();

        mockMvc.perform(post("/api/trials")
                        .header("Authorization", "Bearer " + athleteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/trials - Past date receives 400 Bad Request")
    void createTrial_PastDate_Returns400BadRequest() throws Exception {
        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(athlete.getId())
                .scheduledTime(LocalDateTime.now().minusDays(1)) // In past
                .location("Cooperage Ground, Mumbai")
                .build();

        mockMvc.perform(post("/api/trials")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @DisplayName("POST /api/trials - Duplicate active trial receives 409 Conflict")
    void createTrial_DuplicateActiveTrial_Returns409Conflict() throws Exception {
        Trial existing = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Ground 1")
                .status(TrialStatus.PENDING)
                .build());

        CreateTrialRequest request = CreateTrialRequest.builder()
                .athleteId(athlete.getId())
                .scheduledTime(LocalDateTime.now().plusDays(6))
                .location("Ground 2")
                .build();

        mockMvc.perform(post("/api/trials")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("An active trial invitation already exists for this athlete")));
    }

    @Test
    @DisplayName("PATCH /api/trials/{id}/accept - Athlete accepts trial returns 200 OK")
    void acceptTrial_AthleteOwner_Returns200OK() throws Exception {
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Ground 1")
                .status(TrialStatus.PENDING)
                .build());

        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/accept")
                        .header("Authorization", "Bearer " + athleteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));
    }

    @Test
    @DisplayName("PATCH /api/trials/{id}/accept - Wrong athlete receives 403 Forbidden")
    void acceptTrial_WrongAthlete_Returns403Forbidden() throws Exception {
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete) // Belongs to athleteUser
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Ground 1")
                .status(TrialStatus.PENDING)
                .build());

        // otherAthlete tries to accept it
        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/accept")
                        .header("Authorization", "Bearer " + otherAthleteToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @DisplayName("PATCH /api/trials/{id}/accept - Double accept receives 409 Conflict")
    void acceptTrial_AlreadyAccepted_Returns409Conflict() throws Exception {
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Ground 1")
                .status(TrialStatus.ACCEPTED) // Already accepted
                .build());

        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/accept")
                        .header("Authorization", "Bearer " + athleteToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @DisplayName("PATCH /api/trials/{id}/reschedule - Athlete requests reschedule returns 200 OK")
    void requestReschedule_HappyPath_Returns200OK() throws Exception {
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(3))
                .location("Ground 1")
                .status(TrialStatus.PENDING)
                .build());

        LocalDateTime newDate = LocalDateTime.now().plusDays(7);
        RescheduleTrialRequest request = RescheduleTrialRequest.builder()
                .proposedTime(newDate)
                .reason("Exam schedule collision")
                .build();

        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/reschedule")
                        .header("Authorization", "Bearer " + athleteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("RESCHEDULE_REQUESTED")))
                .andExpect(jsonPath("$.rescheduledTime").exists());
    }

    @Test
    @DisplayName("PATCH /api/trials/{id}/reschedule/approve - Scout approves reschedule returns 200 OK")
    void approveReschedule_HappyPath_Returns200OK() throws Exception {
        LocalDateTime proposedDate = LocalDateTime.now().plusDays(6);
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .rescheduledTime(proposedDate)
                .location("Ground 1")
                .status(TrialStatus.RESCHEDULE_REQUESTED)
                .build());

        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/reschedule/approve")
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")))
                .andExpect(jsonPath("$.rescheduledTime").doesNotExist());
    }

    @Test
    @DisplayName("PATCH /api/trials/{id}/cancel - Wrong scout receives 403 Forbidden")
    void cancelTrial_WrongScout_Returns403Forbidden() throws Exception {
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser) // Owned by scoutUser
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .location("Ground 1")
                .status(TrialStatus.PENDING)
                .build());

        // otherScout tries to cancel it
        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/cancel")
                        .header("Authorization", "Bearer " + otherScoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(CancelTrialRequest.builder().reason("Scout sick").build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/trials/scout - Filter by status returns matching trials")
    void getMyScoutTrials_WithFilter_ReturnsFilteredList() throws Exception {
        trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .location("Ground 1")
                .status(TrialStatus.PENDING)
                .build());

        trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(otherAthlete)
                .scheduledTime(LocalDateTime.now().plusDays(4))
                .location("Ground 2")
                .status(TrialStatus.ACCEPTED)
                .build());

        mockMvc.perform(get("/api/trials/scout?status=PENDING")
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status", is("PENDING")));
    }
}
