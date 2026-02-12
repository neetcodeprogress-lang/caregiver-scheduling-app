package com.caregiver.scheduleservice.repository;

import com.caregiver.scheduleservice.model.Shift;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleRepository extends JpaRepository<Shift, Integer> {
}
