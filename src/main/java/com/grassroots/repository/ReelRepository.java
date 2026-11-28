package com.grassroots.repository;

import com.grassroots.entity.Reel;
import com.grassroots.entity.ReelStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReelRepository extends JpaRepository<Reel, Long> {
    List<Reel> findAllByOrderByCreatedAtDesc();

    @org.springframework.data.jpa.repository.Query("SELECT r FROM Reel r JOIN FETCH r.athlete a JOIN FETCH a.user u WHERE r.status = :status ORDER BY r.createdAt DESC")
    List<Reel> findByStatusOrderByCreatedAtDesc(@org.springframework.data.repository.query.Param("status") ReelStatus status);

    List<Reel> findByAthleteIdOrderByCreatedAtDesc(Long athleteId);
    long countByAthleteId(Long athleteId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("""
            UPDATE Reel r
            SET r.likesCount = (
                SELECT CAST(COUNT(i.id) AS int)
                FROM Interaction i
                WHERE i.reel.id = :reelId AND i.type = com.grassroots.entity.InteractionType.LIKE
            )
            WHERE r.id = :reelId
            """)
    void syncLikesCount(@org.springframework.data.repository.query.Param("reelId") Long reelId);
}
