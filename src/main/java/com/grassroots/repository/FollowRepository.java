package com.grassroots.repository;

import com.grassroots.entity.Follow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FollowRepository extends JpaRepository<Follow, Long> {

    boolean existsByFollowerIdAndFollowingId(Long followerId, Long followingId);

    Optional<Follow> findByFollowerIdAndFollowingId(Long followerId, Long followingId);

    long countByFollowingId(Long followingId); // Number of users following this user (Followers)

    long countByFollowerId(Long followerId); // Number of users this user is following (Following)

    @Query("SELECT f FROM Follow f JOIN FETCH f.follower u WHERE f.following.id = :userId ORDER BY f.createdAt DESC")
    List<Follow> findFollowersByUserId(@Param("userId") Long userId);

    @Query("SELECT f FROM Follow f JOIN FETCH f.following u WHERE f.follower.id = :userId ORDER BY f.createdAt DESC")
    List<Follow> findFollowingByUserId(@Param("userId") Long userId);
}
