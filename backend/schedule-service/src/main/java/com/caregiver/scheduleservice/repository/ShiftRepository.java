package com.caregiver.scheduleservice.repository;

import com.caregiver.scheduleservice.model.Shift;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShiftRepository extends JpaRepository<Shift, Integer> {

}