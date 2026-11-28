package com.grassroots.repository;

import com.grassroots.dto.MapPinResponse;
import com.grassroots.entity.AgeGroup;
import com.grassroots.entity.Athlete;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AthleteRepository extends JpaRepository<Athlete, Long> {

    Optional<Athlete> findByUserId(Long userId);
    Optional<Athlete> findByUserEmail(String email);

    /**
     * Optional multi-filter search with fetch join on user to eliminate N+1 queries.
     * Dedicated countQuery prevents in-memory pagination warnings.
     */
    @Query(value = """
            SELECT a FROM Athlete a
            JOIN FETCH a.user u
            WHERE (:sport    IS NULL OR LOWER(a.sport) = LOWER(:sport))
              AND (:state    IS NULL OR LOWER(a.state) = LOWER(:state))
              AND (:ageGroup IS NULL OR a.ageGroup = :ageGroup)
            """,
            countQuery = """
            SELECT COUNT(a) FROM Athlete a
            WHERE (:sport    IS NULL OR LOWER(a.sport) = LOWER(:sport))
              AND (:state    IS NULL OR LOWER(a.state) = LOWER(:state))
              AND (:ageGroup IS NULL OR a.ageGroup = :ageGroup)
            """)
    Page<Athlete> searchAthletes(
            @Param("sport")    String sport,
            @Param("state")    String state,
            @Param("ageGroup") AgeGroup ageGroup,
            Pageable pageable
    );

    @Query(value = """
            SELECT a FROM Athlete a
            JOIN FETCH a.user u
            WHERE (:sport    IS NULL OR LOWER(a.sport) = LOWER(:sport))
              AND (:position IS NULL OR LOWER(a.position) LIKE LOWER(CONCAT('%', :position, '%')))
              AND (:state    IS NULL OR LOWER(a.state) = LOWER(:state))
              AND (:city     IS NULL OR LOWER(a.city) = LOWER(:city))
              AND (:ageGroup IS NULL OR a.ageGroup = :ageGroup)
              AND (:query    IS NULL OR (LOWER(u.name) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%'))))
            """,
            countQuery = """
            SELECT COUNT(a) FROM Athlete a
            JOIN a.user u
            WHERE (:sport    IS NULL OR LOWER(a.sport) = LOWER(:sport))
              AND (:position IS NULL OR LOWER(a.position) LIKE LOWER(CONCAT('%', :position, '%')))
              AND (:state    IS NULL OR LOWER(a.state) = LOWER(:state))
              AND (:city     IS NULL OR LOWER(a.city) = LOWER(:city))
              AND (:ageGroup IS NULL OR a.ageGroup = :ageGroup)
              AND (:query    IS NULL OR (LOWER(u.name) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%'))))
            """)
    Page<Athlete> searchAthletesAdvanced(
            @Param("sport")    String sport,
            @Param("position") String position,
            @Param("state")    String state,
            @Param("city")     String city,
            @Param("ageGroup") AgeGroup ageGroup,
            @Param("query")    String query,
            Pageable pageable
    );

    /**
     * Optimized map pin projection fetching only needed pin coordinates & name.
     * Supports optional viewport bounding box (minLat, maxLat, minLng, maxLng)
     * without loading entire Athlete or PerformanceMetric object graphs.
     */
    @Query("""
            SELECT new com.grassroots.dto.MapPinResponse(
                a.id, u.name, a.sport, a.city, a.latitude, a.longitude
            )
            FROM Athlete a
            JOIN a.user u
            WHERE a.latitude IS NOT NULL AND a.longitude IS NOT NULL
              AND (:minLat IS NULL OR a.latitude >= :minLat)
              AND (:maxLat IS NULL OR a.latitude <= :maxLat)
              AND (:minLng IS NULL OR a.longitude >= :minLng)
              AND (:maxLng IS NULL OR a.longitude <= :maxLng)
            """)
    List<MapPinResponse> findMapPins(
            @Param("minLat") Double minLat,
            @Param("maxLat") Double maxLat,
            @Param("minLng") Double minLng,
            @Param("maxLng") Double maxLng
    );
}
