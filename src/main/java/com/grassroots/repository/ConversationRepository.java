package com.grassroots.repository;

import com.grassroots.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByConnectionId(Long connectionId);

    @Query("""
        SELECT c FROM Conversation c
        JOIN FETCH c.connection conn
        JOIN FETCH conn.scout s
        JOIN FETCH conn.athlete a
        WHERE (conn.scout.id = :userId OR conn.athlete.id = :userId)
          AND conn.status = 'ACCEPTED'
        ORDER BY c.updatedAt DESC
    """)
    List<Conversation> findUserConversations(@Param("userId") Long userId);
}
