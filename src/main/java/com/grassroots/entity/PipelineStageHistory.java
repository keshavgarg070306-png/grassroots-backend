package com.grassroots.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Immutable historical ledger recording every stage transition within the talent pipeline.
 */
@Entity
@Table(name = "pipeline_stage_history")
@Getter
@Setter
@ToString(exclude = {"pipelineEntry", "movedByUser"})
@EqualsAndHashCode(of = "id")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PipelineStageHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pipeline_entry_id", nullable = false)
    private PipelineEntry pipelineEntry;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_stage", length = 32)
    private PipelineStage fromStage;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_stage", nullable = false, length = 32)
    private PipelineStage toStage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moved_by_user_id", nullable = false)
    private User movedByUser;

    @Column(length = 500)
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;
}
