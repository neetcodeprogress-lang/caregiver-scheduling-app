package com.caregiver.carelogservice.repository;

import com.caregiver.carelogservice.model.CareLog;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CareLogRepository extends MongoRepository<CareLog, String> {

}
