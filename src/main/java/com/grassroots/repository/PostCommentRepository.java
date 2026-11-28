package com.grassroots.repository;

import com.grassroots.entity.PostComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PostCommentRepository extends JpaRepository<PostComment, Long> {

    @Query("SELECT c FROM PostComment c JOIN FETCH c.user u WHERE c.post.id = :postId ORDER BY c.createdAt DESC")
    Page<PostComment> findByPostIdOrderByCreatedAtDesc(@Param("postId") Long postId, Pageable pageable);

    long countByPostId(Long postId);
}
