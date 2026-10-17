package com.caregiver.carelogservice.repository;

import com.caregiver.carelogservice.model.CareLog;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface CareLogRepository extends MongoRepository<CareLog, String> {
    List<CareLog> findAllByOrderByCreatedAtDesc();
}
