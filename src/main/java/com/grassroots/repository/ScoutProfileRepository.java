package com.grassroots.repository;

import com.grassroots.entity.ScoutProfile;
import com.grassroots.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ScoutProfileRepository extends JpaRepository<ScoutProfile, Long> {
    Optional<ScoutProfile> findByUser(User user);
    Optional<ScoutProfile> findByUserId(Long userId);
    boolean existsByUserId(Long userId);
}
