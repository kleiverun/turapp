package com.ole.turapp.repository;

import com.ole.turapp.model.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {
    List<Trip> findByUserId(Long userId);
    Optional<Trip> findByIdAndUserId(Long id, Long userId);
    boolean existsByUserIdAndGarminActivityId(Long userId, Long garminActivityId);
    boolean existsByUserIdAndStartedAt(Long userId, Instant startedAt);
}