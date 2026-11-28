package com.grassroots.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "reels")
@Getter
@Setter
@ToString(exclude = "athlete")
@EqualsAndHashCode(of = "id")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "athlete_id", nullable = false)
    private Athlete athlete;

    @Column(nullable = false)
    private String videoUrl;

    @Builder.Default
    @Column(length = 20)
    private String mediaType = "VIDEO"; // "VIDEO" or "PHOTO"

    private String thumbnailUrl;
    private String location;

    private String description;

    @Column(columnDefinition = "TEXT")
    private String aiMetadata; // JSON string for skeletal tracking data

    @Builder.Default
    private Integer likesCount = 0;

    @Builder.Default
    private Integer sharesCount = 0;

    @Builder.Default
    private Integer commentsCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ReelStatus status = ReelStatus.PENDING;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
