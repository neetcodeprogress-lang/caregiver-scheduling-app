package com.caregiver.scheduleservice.repository;

import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.model.Shift;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface ShiftRepository extends JpaRepository<Shift, Integer> {
    List<ShiftResponse> getShiftsByKeycloakId(String kId);

    List<Shift> findByKeycloakId(String keycloakId);
    List<Shift> findByUserIdAndDate(Integer userId, LocalDate date);
}