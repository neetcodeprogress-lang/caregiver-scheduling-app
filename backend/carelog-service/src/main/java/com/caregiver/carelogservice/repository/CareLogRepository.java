package com.caregiver.carelogservice.repository;

import com.caregiver.carelogservice.model.CareLog;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface CareLogRepository extends MongoRepository<CareLog, String> {
    List<CareLog> findAllByOrderByCreatedAtDesc();

    // Newest first, only logs created after the cutoff (used for "last N days")
    List<CareLog> findByCreatedAtAfterOrderByCreatedAtDesc(Instant cutoff);
}
