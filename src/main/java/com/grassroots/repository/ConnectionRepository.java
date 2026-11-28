package com.grassroots.repository;

import com.grassroots.entity.Connection;
import com.grassroots.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConnectionRepository extends JpaRepository<Connection, Long> {

    Optional<Connection> findByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    boolean existsByScoutIdAndAthleteId(Long scoutId, Long athleteId);

    @Query("SELECT c FROM Connection c JOIN FETCH c.scout s JOIN FETCH c.athlete a WHERE c.scout.id = :scoutId ORDER BY c.updatedAt DESC")
    List<Connection> findByScoutId(@Param("scoutId") Long scoutId);

    @Query("SELECT c FROM Connection c JOIN FETCH c.scout s JOIN FETCH c.athlete a WHERE c.athlete.id = :athleteId ORDER BY c.updatedAt DESC")
    List<Connection> findByAthleteId(@Param("athleteId") Long athleteId);

    @Query("SELECT c FROM Connection c JOIN FETCH c.scout s JOIN FETCH c.athlete a WHERE c.scout.id = :scoutId AND c.status = :status ORDER BY c.updatedAt DESC")
    List<Connection> findByScoutIdAndStatus(@Param("scoutId") Long scoutId, @Param("status") ConnectionStatus status);

    @Query("SELECT c FROM Connection c JOIN FETCH c.scout s JOIN FETCH c.athlete a WHERE c.athlete.id = :athleteId AND c.status = :status ORDER BY c.updatedAt DESC")
    List<Connection> findByAthleteIdAndStatus(@Param("athleteId") Long athleteId, @Param("status") ConnectionStatus status);

    long countByAthleteIdAndStatus(Long athleteId, ConnectionStatus status);

    long countByScoutIdAndStatus(Long scoutId, ConnectionStatus status);
}
