package com.grassroots.repository;

import com.grassroots.entity.Shortlist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShortlistRepository extends JpaRepository<Shortlist, Long> {

    @Query("SELECT s FROM Shortlist s JOIN FETCH s.athlete a JOIN FETCH a.user u JOIN FETCH s.scout sc WHERE s.scout.id = :scoutId ORDER BY s.createdAt DESC")
    List<Shortlist> findByScoutId(@Param("scoutId") Long scoutId);

    @Query("SELECT s FROM Shortlist s JOIN FETCH s.athlete a JOIN FETCH a.user u JOIN FETCH s.scout sc WHERE s.athlete.id = :athleteId ORDER BY s.createdAt DESC")
    List<Shortlist> findByAthleteId(@Param("athleteId") Long athleteId);

    Optional<Shortlist> findByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    boolean existsByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    void deleteByScoutIdAndAthleteId(Long scoutId, Long athleteId);
}
