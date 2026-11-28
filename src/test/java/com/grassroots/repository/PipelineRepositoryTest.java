package com.grassroots.repository;

import com.grassroots.entity.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
class PipelineRepositoryTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private PipelineEntryRepository pipelineEntryRepository;

    @Autowired
    private PipelineStageHistoryRepository pipelineStageHistoryRepository;

    @Autowired
    private TrialRepository trialRepository;

    private User scout;
    private User athleteUser;
    private Athlete athlete;

    @BeforeEach
    void setUp() {
        scout = User.builder()
                .name("Senior Scout Jose")
                .email("scout.jose@example.com")
                .passwordHash("hashedpassword")
                .role(Role.SCOUT)
                .emailVerified(true)
                .provider("LOCAL")
                .build();
        entityManager.persist(scout);

        athleteUser = User.builder()
                .name("Arjun Young")
                .email("arjun.young@example.com")
                .passwordHash("hashedpassword")
                .role(Role.ATHLETE)
                .emailVerified(true)
                .provider("LOCAL")
                .build();
        entityManager.persist(athleteUser);

        athlete = Athlete.builder()
                .user(athleteUser)
                .sport("Football")
                .ageGroup(AgeGroup.U19)
                .city("Mumbai")
                .state("Maharashtra")
                .bio("Fast-paced winger with precise crossing.")
                .build();
        entityManager.persist(athlete);

        entityManager.flush();
    }

    @Test
    @DisplayName("Persist and query PipelineEntry by scout and athlete")
    void persistPipelineEntry_Success() {
        PipelineEntry entry = PipelineEntry.builder()
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .notes("Observed during Mumbai regional cup")
                .build();

        PipelineEntry saved = pipelineEntryRepository.save(entry);
        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());

        Optional<PipelineEntry> found = pipelineEntryRepository.findByScoutIdAndAthleteId(scout.getId(), athlete.getId());
        assertTrue(found.isPresent());
        assertEquals(PipelineStage.SPOTTED, found.get().getCurrentStage());
        assertEquals("Observed during Mumbai regional cup", found.get().getNotes());
    }

    @Test
    @DisplayName("Enforce unique constraint uk_pipeline_scout_athlete")
    void duplicatePipelineEntry_ThrowsDataIntegrityViolationException() {
        PipelineEntry entry1 = PipelineEntry.builder()
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.SPOTTED)
                .build();
        pipelineEntryRepository.saveAndFlush(entry1);

        PipelineEntry entry2 = PipelineEntry.builder()
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.INVITED)
                .build();

        assertThrows(DataIntegrityViolationException.class, () -> {
            pipelineEntryRepository.saveAndFlush(entry2);
        });
    }

    @Test
    @DisplayName("Persist and query PipelineStageHistory records")
    void persistPipelineStageHistory_Success() {
        PipelineEntry entry = PipelineEntry.builder()
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.INVITED)
                .build();
        entityManager.persist(entry);

        PipelineStageHistory history = PipelineStageHistory.builder()
                .pipelineEntry(entry)
                .fromStage(PipelineStage.SPOTTED)
                .toStage(PipelineStage.INVITED)
                .movedByUser(scout)
                .reason("Scheduled trial for upcoming weekend")
                .build();
        pipelineStageHistoryRepository.save(history);
        entityManager.flush();

        List<PipelineStageHistory> records = pipelineStageHistoryRepository.findByPipelineEntryIdOrderByCreatedAtDesc(entry.getId());
        assertEquals(1, records.size());
        assertEquals(PipelineStage.SPOTTED, records.get(0).getFromStage());
        assertEquals(PipelineStage.INVITED, records.get(0).getToStage());
        assertEquals(scout.getId(), records.get(0).getMovedByUser().getId());
    }

    @Test
    @DisplayName("Persist and query Trial with relations and status filter")
    void persistTrial_Success() {
        PipelineEntry entry = PipelineEntry.builder()
                .scout(scout)
                .athlete(athlete)
                .currentStage(PipelineStage.INVITED)
                .build();
        entityManager.persist(entry);

        LocalDateTime scheduledDate = LocalDateTime.now().plusDays(5);
        Trial trial = Trial.builder()
                .scout(scout)
                .athlete(athlete)
                .pipelineEntry(entry)
                .scheduledTime(scheduledDate)
                .location("Cooperage Football Stadium, Mumbai")
                .status(TrialStatus.PENDING)
                .notes("Bring turf boots and club kit")
                .build();

        Trial saved = trialRepository.save(trial);
        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());

        List<Trial> pendingTrials = trialRepository.findByScoutIdAndStatus(scout.getId(), TrialStatus.PENDING);
        assertEquals(1, pendingTrials.size());
        assertEquals("Cooperage Football Stadium, Mumbai", pendingTrials.get(0).getLocation());
        assertEquals(TrialStatus.PENDING, pendingTrials.get(0).getStatus());
    }
}
