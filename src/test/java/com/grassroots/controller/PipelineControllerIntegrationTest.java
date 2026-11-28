package com.grassroots.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.grassroots.dto.AddToPipelineRequest;
import com.grassroots.dto.MoveStageRequest;
import com.grassroots.dto.UpdateNotesRequest;
import com.grassroots.entity.*;
import com.grassroots.repository.*;
import com.grassroots.security.JwtUtil;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for PipelineController (13 tests).
 * All tests share a @Transactional boundary so DB changes are rolled back after each test.
 */
@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class PipelineControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private AthleteRepository athleteRepository;
    @Autowired private PipelineEntryRepository pipelineEntryRepository;
    @Autowired private PipelineStageHistoryRepository pipelineStageHistoryRepository;
    @Autowired private TrialRepository trialRepository;
    @Autowired private JwtUtil jwtUtil;

    private User scoutUser;
    private User otherScoutUser;
    private User athleteUser;
    private Athlete athlete;
    private Athlete otherAthlete;

    private String scoutToken;
    private String otherScoutToken;
    private String athleteToken;

    @BeforeEach
    void setUp() {
        // Clean up in dependency order
        trialRepository.deleteAll();
        pipelineStageHistoryRepository.deleteAll();
        pipelineEntryRepository.deleteAll();
        athleteRepository.deleteAll();
        userRepository.deleteAll();

        scoutUser = userRepository.save(User.builder()
                .name("Jose Scout")
                .email("jose@radar.com")
                .passwordHash("hashed")
                .role(Role.SCOUT)
                .emailVerified(true)
                .provider("LOCAL")
                .build());
        scoutToken = jwtUtil.generateToken(scoutUser.getEmail(), scoutUser.getRole().name());

        otherScoutUser = userRepository.save(User.builder()
                .name("Pep Scout")
                .email("pep@radar.com")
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

        User otherAthleteUser = userRepository.save(User.builder()
                .name("Rohan Other")
                .email("rohan@radar.com")
                .passwordHash("hashed")
                .role(Role.ATHLETE)
                .emailVerified(true)
                .provider("LOCAL")
                .build());

        otherAthlete = athleteRepository.save(Athlete.builder()
                .user(otherAthleteUser)
                .sport("Cricket")
                .ageGroup(AgeGroup.U19)
                .city("Delhi")
                .state("Delhi")
                .build());
    }

    // -------------------------------------------------------------------------
    // 1. POST /api/scout/pipeline — Scout adds athlete → 201
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("POST /pipeline - Scout adds athlete returns 201 Created")
    void addToPipeline_ScoutRole_Returns201() throws Exception {
        AddToPipelineRequest request = AddToPipelineRequest.builder()
                .athleteId(athlete.getId())
                .notes("Fast winger, worth watching")
                .build();

        mockMvc.perform(post("/api/scout/pipeline")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.currentStage", is("SPOTTED")))
                .andExpect(jsonPath("$.athleteName", is("Arjun Player")))
                .andExpect(jsonPath("$.sport", is("Football")))
                .andExpect(jsonPath("$.validNextStages", hasItem("INVITED")));
    }

    // -------------------------------------------------------------------------
    // 2. POST /api/scout/pipeline — Athlete role → 403
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("POST /pipeline - Athlete role receives 403 Forbidden")
    void addToPipeline_AthleteRole_Returns403() throws Exception {
        AddToPipelineRequest request = AddToPipelineRequest.builder()
                .athleteId(athlete.getId())
                .build();

        mockMvc.perform(post("/api/scout/pipeline")
                        .header("Authorization", "Bearer " + athleteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // -------------------------------------------------------------------------
    // 3. POST /api/scout/pipeline — Duplicate add → 409
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("POST /pipeline - Duplicate athlete in pipeline returns 409 Conflict")
    void addToPipeline_Duplicate_Returns409() throws Exception {
        // Pre-existing entry
        pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .build());

        AddToPipelineRequest request = AddToPipelineRequest.builder()
                .athleteId(athlete.getId())
                .build();

        mockMvc.perform(post("/api/scout/pipeline")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("already in your pipeline")));
    }

    // -------------------------------------------------------------------------
    // 4. GET /api/scout/pipeline — Paginated list → 200
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("GET /pipeline - Paginated list returns 200 with content")
    void getMyPipeline_Returns200WithContent() throws Exception {
        pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());
        pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(otherAthlete).currentStage(PipelineStage.SPOTTED).build());

        mockMvc.perform(get("/api/scout/pipeline?page=0&size=10")
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", is(2)));
    }

    // -------------------------------------------------------------------------
    // 5. GET /api/scout/pipeline/grouped — All 5 stage keys present → 200
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("GET /pipeline/grouped - Returns 200 with all 5 stage keys")
    void getGroupedPipeline_Returns200AllStages() throws Exception {
        pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        mockMvc.perform(get("/api/scout/pipeline/grouped")
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.SPOTTED").isArray())
                .andExpect(jsonPath("$.INVITED").isArray())
                .andExpect(jsonPath("$.TRIAL_DONE").isArray())
                .andExpect(jsonPath("$.SHORTLISTED").isArray())
                .andExpect(jsonPath("$.OFFERED").isArray())
                .andExpect(jsonPath("$.SPOTTED", hasSize(1)));
    }

    // -------------------------------------------------------------------------
    // 6. PATCH /api/scout/pipeline/{id}/stage — Valid transition → 200
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("PATCH /pipeline/{id}/stage - Valid SPOTTED→INVITED returns 200")
    void moveStage_ValidTransition_Returns200() throws Exception {
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        MoveStageRequest request = MoveStageRequest.builder()
                .newStage(PipelineStage.INVITED)
                .reason("Trial invitation sent")
                .build();

        mockMvc.perform(patch("/api/scout/pipeline/" + entry.getId() + "/stage")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStage", is("INVITED")));
    }

    // -------------------------------------------------------------------------
    // 7. PATCH /api/scout/pipeline/{id}/stage — Invalid jump → 409
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("PATCH /pipeline/{id}/stage - Illegal SPOTTED→OFFERED returns 409")
    void moveStage_IllegalJump_Returns409() throws Exception {
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        MoveStageRequest request = MoveStageRequest.builder()
                .newStage(PipelineStage.OFFERED)
                .build();

        mockMvc.perform(patch("/api/scout/pipeline/" + entry.getId() + "/stage")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").exists());
    }

    // -------------------------------------------------------------------------
    // 8. PATCH /api/scout/pipeline/{id}/stage — Wrong owner → 403
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("PATCH /pipeline/{id}/stage - Wrong scout owner returns 403")
    void moveStage_WrongOwner_Returns403() throws Exception {
        // Entry owned by scoutUser
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        // otherScout tries to move it
        MoveStageRequest request = MoveStageRequest.builder()
                .newStage(PipelineStage.INVITED)
                .build();

        mockMvc.perform(patch("/api/scout/pipeline/" + entry.getId() + "/stage")
                        .header("Authorization", "Bearer " + otherScoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // -------------------------------------------------------------------------
    // 9. GET /api/scout/pipeline/{id}/history — Returns audit trail → 200
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("GET /pipeline/{id}/history - Returns stage history list")
    void getStageHistory_Returns200WithHistory() throws Exception {
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        pipelineStageHistoryRepository.save(com.grassroots.entity.PipelineStageHistory.builder()
                .pipelineEntry(entry)
                .fromStage(null)
                .toStage(PipelineStage.SPOTTED)
                .movedByUser(scoutUser)
                .reason("Added to pipeline")
                .build());

        mockMvc.perform(get("/api/scout/pipeline/" + entry.getId() + "/history")
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].toStage", is("SPOTTED")))
                .andExpect(jsonPath("$[0].movedByUserName", is("Jose Scout")));
    }

    // -------------------------------------------------------------------------
    // 10. PATCH /api/scout/pipeline/{id}/notes — Updates note → 200
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("PATCH /pipeline/{id}/notes - Updates notes returns 200")
    void updateNotes_Returns200() throws Exception {
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        UpdateNotesRequest request = UpdateNotesRequest.builder()
                .notes("Excellent first touch, needs work on left foot")
                .build();

        mockMvc.perform(patch("/api/scout/pipeline/" + entry.getId() + "/notes")
                        .header("Authorization", "Bearer " + scoutToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes", is("Excellent first touch, needs work on left foot")));
    }

    // -------------------------------------------------------------------------
    // 11. DELETE /api/scout/pipeline/{id} — Removes entry → 204
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("DELETE /pipeline/{id} - Scout removes entry returns 204 No Content")
    void removePipelineEntry_Returns204() throws Exception {
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        mockMvc.perform(delete("/api/scout/pipeline/" + entry.getId())
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isNoContent());
    }

    // -------------------------------------------------------------------------
    // 12. DELETE /api/scout/pipeline/{id} — Wrong owner → 403
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("DELETE /pipeline/{id} - Wrong scout owner returns 403")
    void removePipelineEntry_WrongOwner_Returns403() throws Exception {
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.SPOTTED).build());

        mockMvc.perform(delete("/api/scout/pipeline/" + entry.getId())
                        .header("Authorization", "Bearer " + otherScoutToken))
                .andExpect(status().isForbidden());
    }

    // -------------------------------------------------------------------------
    // 13. Cross-task: completing a trial via TrialService moves entry to TRIAL_DONE
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("PATCH /api/trials/{id}/complete - Completing trial moves pipeline entry to TRIAL_DONE")
    void completeTrial_MovesEntryToTrialDone() throws Exception {
        // Set up pipeline entry at INVITED
        PipelineEntry entry = pipelineEntryRepository.save(PipelineEntry.builder()
                .scout(scoutUser).athlete(athlete).currentStage(PipelineStage.INVITED).build());

        // Set up an ACCEPTED trial linked to the pipeline entry
        Trial trial = trialRepository.save(Trial.builder()
                .scout(scoutUser)
                .athlete(athlete)
                .pipelineEntry(entry)
                .scheduledTime(LocalDateTime.now().plusDays(2))
                .location("Cooperage Ground")
                .status(TrialStatus.ACCEPTED)
                .build());

        mockMvc.perform(patch("/api/trials/" + trial.getId() + "/complete")
                        .header("Authorization", "Bearer " + scoutToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")));

        // Verify the pipeline entry was moved to TRIAL_DONE
        PipelineEntry refreshed = pipelineEntryRepository.findById(entry.getId()).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(PipelineStage.TRIAL_DONE, refreshed.getCurrentStage());
    }
}
