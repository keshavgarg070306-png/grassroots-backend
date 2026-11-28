package com.grassroots.repository;

import com.grassroots.entity.Trial;
import com.grassroots.entity.TrialStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TrialRepository extends JpaRepository<Trial, Long> {

    List<Trial> findByScoutIdOrderByScheduledTimeDesc(Long scoutId);

    List<Trial> findByAthleteIdOrderByScheduledTimeDesc(Long athleteId);

    List<Trial> findByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    List<Trial> findByScoutIdAndStatus(Long scoutId, TrialStatus status);

    List<Trial> findByAthleteIdAndStatus(Long athleteId, TrialStatus status);

    List<Trial> findByScoutIdAndStatusOrderByScheduledTimeDesc(Long scoutId, TrialStatus status);

    List<Trial> findByAthleteIdAndStatusOrderByScheduledTimeDesc(Long athleteId, TrialStatus status);

    List<Trial> findByPipelineEntryId(Long pipelineEntryId);

    boolean existsByScoutIdAndAthleteIdAndStatusIn(Long scoutId, Long athleteId, List<TrialStatus> statuses);

    /**
     * Returns the most-recent trial for each pipeline entry in the given set of IDs.
     * Used by PipelineService to resolve latest trial status for all cards in one SQL round-trip,
     * avoiding an N+1 query on the grouped Kanban endpoint.
     *
     * Result rows are Object[] {pipelineEntryId (Long), status (TrialStatus)}.
     */
    @Query("SELECT t.pipelineEntry.id, t.status " +
           "FROM Trial t " +
           "WHERE t.pipelineEntry.id IN :entryIds " +
           "AND t.createdAt = (" +
           "  SELECT MAX(t2.createdAt) FROM Trial t2 " +
           "  WHERE t2.pipelineEntry.id = t.pipelineEntry.id" +
           ")")
    List<Object[]> findLatestTrialStatusByEntryIds(@Param("entryIds") List<Long> entryIds);
}


