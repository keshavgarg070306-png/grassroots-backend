package com.grassroots.repository;

import com.grassroots.entity.DirectMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DirectMessageRepository extends JpaRepository<DirectMessage, Long> {

    @Query(value = "SELECT dm FROM DirectMessage dm JOIN FETCH dm.sender WHERE dm.conversation.id = :conversationId ORDER BY dm.createdAt ASC",
           countQuery = "SELECT COUNT(dm) FROM DirectMessage dm WHERE dm.conversation.id = :conversationId")
    Page<DirectMessage> findByConversationId(@Param("conversationId") Long conversationId, Pageable pageable);

    Optional<DirectMessage> findFirstByConversationIdOrderByCreatedAtDesc(Long conversationId);

    long countByConversationIdAndIsReadFalseAndSenderIdNot(Long conversationId, Long userId);
}
