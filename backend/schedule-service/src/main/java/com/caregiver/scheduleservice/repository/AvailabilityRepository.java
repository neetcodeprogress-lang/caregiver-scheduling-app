package com.caregiver.scheduleservice.repository;


import com.caregiver.scheduleservice.model.Availability;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvailabilityRepository extends JpaRepository<Availability, Integer> {

}