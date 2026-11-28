package com.grassroots.ai;

import com.grassroots.entity.Athlete;
import com.grassroots.entity.PerformanceMetric;
import com.grassroots.repository.PerformanceMetricRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Embedding pipeline service that generates and stores vector embeddings
 * for athlete profiles. Only active when a VectorStore bean is available
 * (i.e., when running with PostgreSQL + PgVector, not H2).
 */
@Service
@ConditionalOnBean(VectorStore.class)
@RequiredArgsConstructor
@Slf4j
public class EmbeddingService {

    private final VectorStore vectorStore;
    private final PerformanceMetricRepository metricRepository;

    /**
     * Index an athlete profile as a vector embedding document.
     * Called from AthleteService on create/update to keep embeddings in sync.
     */
    public void indexAthlete(Athlete athlete) {
        try {
            // First remove any existing embedding for this athlete
            deleteAthleteEmbedding(athlete.getId());

            // Build rich text representation
            String content = buildAthleteDocument(athlete);

            // Create document with metadata for filtered retrieval
            Document doc = new Document(content, Map.of(
                    "athleteId", athlete.getId().toString(),
                    "sport", athlete.getSport() != null ? athlete.getSport() : "",
                    "state", athlete.getState() != null ? athlete.getState() : "",
                    "ageGroup", athlete.getAgeGroup() != null ? athlete.getAgeGroup().name() : "",
                    "city", athlete.getCity() != null ? athlete.getCity() : "",
                    "type", "athlete_profile"
            ));

            vectorStore.add(List.of(doc));
            log.info("Indexed embedding for athlete ID={}, name={}", athlete.getId(),
                    athlete.getUser() != null ? athlete.getUser().getName() : "unknown");

        } catch (Exception e) {
            // Embedding failures should not break profile updates
            log.error("Failed to index embedding for athlete ID={}: {}", athlete.getId(), e.getMessage());
        }
    }

    /**
     * Remove stale embeddings when an athlete profile is deleted.
     */
    public void deleteAthleteEmbedding(Long athleteId) {
        try {
            vectorStore.delete(List.of("athlete_" + athleteId));
        } catch (Exception e) {
            log.debug("No existing embedding to delete for athlete ID={}", athleteId);
        }
    }

    private String buildAthleteDocument(Athlete athlete) {
        StringBuilder sb = new StringBuilder();

        String name = athlete.getUser() != null ? athlete.getUser().getName() : "Unknown";
        sb.append(String.format("Athlete: %s\n", name));
        sb.append(String.format("Sport: %s\n", athlete.getSport()));
        sb.append(String.format("Age Group: %s\n", athlete.getAgeGroup()));
        sb.append(String.format("Location: %s, %s\n",
                athlete.getCity() != null ? athlete.getCity() : "N/A",
                athlete.getState() != null ? athlete.getState() : "N/A"));

        if (athlete.getBio() != null && !athlete.getBio().isBlank()) {
            sb.append(String.format("Bio: %s\n", athlete.getBio()));
        }

        // Include recent performance metrics
        List<PerformanceMetric> metrics = metricRepository.findByAthleteOrderByTimestampDesc(athlete);
        if (!metrics.isEmpty()) {
            sb.append("Performance Metrics:\n");
            metrics.stream().limit(10).forEach(m ->
                    sb.append(String.format("  %s: %.1f\n", m.getMetricType(), m.getMetricValue())));
        }

        return sb.toString();
    }
}
