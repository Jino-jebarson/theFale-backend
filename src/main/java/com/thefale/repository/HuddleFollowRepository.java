package com.thefale.repository;

import com.thefale.entity.HuddleFollow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HuddleFollowRepository extends JpaRepository<HuddleFollow, UUID> {
    boolean existsByFollowerIdAndFollowedId(UUID followerId, UUID followedId);
    Optional<HuddleFollow> findByFollowerIdAndFollowedId(UUID followerId, UUID followedId);
    Optional<HuddleFollow> findByFollowedIdAndFollowerId(UUID followedId, UUID followerId);
    List<HuddleFollow> findByFollowerIdOrderByCreatedAtDesc(UUID followerId);
    List<HuddleFollow> findByFollowedIdOrderByCreatedAtDesc(UUID followedId);
    long countByFollowerId(UUID followerId);
    long countByFollowedId(UUID followedId);
}
