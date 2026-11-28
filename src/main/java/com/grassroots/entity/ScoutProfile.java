package com.grassroots.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "scout_profiles")
@Getter
@Setter
@ToString(exclude = "user")
@EqualsAndHashCode(of = "id")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScoutProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    private String organization;
    private String specialization;
    private String location;
    private String experience;

    @Column(columnDefinition = "TEXT")
    private String bio;

    private String contactPhone;

    @Column(name = "phone_public")
    @Builder.Default
    private boolean phonePublic = false;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
