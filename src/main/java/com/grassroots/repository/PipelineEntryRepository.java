package com.grassroots.repository;

import com.grassroots.entity.PipelineEntry;
import com.grassroots.entity.PipelineStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PipelineEntryRepository extends JpaRepository<PipelineEntry, Long> {

    Optional<PipelineEntry> findByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    List<PipelineEntry> findByScoutId(Long scoutId);

    List<PipelineEntry> findByAthleteId(Long athleteId);

    List<PipelineEntry> findByScoutIdAndCurrentStage(Long scoutId, PipelineStage currentStage);

    boolean existsByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    /**
     * Bulk fetch for the Kanban grouped view: joins Athlete and User in a single JPQL query
     * to avoid N+1 select statements when mapping all cards for the scout's pipeline.
     */
    @Query("SELECT p FROM PipelineEntry p " +
           "JOIN FETCH p.athlete a " +
           "JOIN FETCH a.user u " +
           "WHERE p.scout.id = :scoutId " +
           "ORDER BY p.updatedAt DESC")
    List<PipelineEntry> findAllByScoutIdWithAthleteAndUser(@Param("scoutId") Long scoutId);

    /**
     * Paginated pipeline list with optional sport and stage filters.
     * Uses JPQL coalesce pattern (:sport IS NULL OR ...) so callers can pass null to skip a filter.
     */
    @Query("SELECT p FROM PipelineEntry p " +
           "JOIN FETCH p.athlete a " +
           "JOIN FETCH a.user u " +
           "WHERE p.scout.id = :scoutId " +
           "AND (:stage IS NULL OR p.currentStage = :stage) " +
           "AND (:sport IS NULL OR a.sport = :sport) " +
           "ORDER BY p.updatedAt DESC")
    Page<PipelineEntry> findByScoutIdWithFilters(
            @Param("scoutId") Long scoutId,
            @Param("stage") PipelineStage stage,
            @Param("sport") String sport,
            Pageable pageable);
}

