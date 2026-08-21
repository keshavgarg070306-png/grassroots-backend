package com.grassroots.repository;

import com.grassroots.entity.Reel;
import com.grassroots.entity.ReelStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReelRepository extends JpaRepository<Reel, Long> {
    List<Reel> findAllByOrderByCreatedAtDesc();
    List<Reel> findByStatusOrderByCreatedAtDesc(ReelStatus status);
}
