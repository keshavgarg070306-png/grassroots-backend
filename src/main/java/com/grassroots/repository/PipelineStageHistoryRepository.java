package com.grassroots.repository;

import com.grassroots.entity.PipelineStageHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PipelineStageHistoryRepository extends JpaRepository<PipelineStageHistory, Long> {

    List<PipelineStageHistory> findByPipelineEntryIdOrderByCreatedAtDesc(Long pipelineEntryId);

    List<PipelineStageHistory> findByMovedByUserIdOrderByCreatedAtDesc(Long movedByUserId);
}
