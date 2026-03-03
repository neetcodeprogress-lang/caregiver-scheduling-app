package com.caregiver.scheduleservice.repository;


import com.caregiver.scheduleservice.model.Availability;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

public interface AvailabilityRepository extends JpaRepository<Availability, Integer> {
    List<Availability> findAllByUserId(Integer userId);
    Optional<Availability> findByUserId(Integer userId);
    List<Availability> findByKeycloakId(String keycloakId);
    Optional<Availability> findByKeycloakIdAndDay(String keyCloakId, DayOfWeek day);
}