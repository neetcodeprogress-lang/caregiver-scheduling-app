package com.caregiver.carelogservice.service;

import com.caregiver.carelogservice.dto.CareLogRequest;
import com.caregiver.carelogservice.dto.CareLogResponse;
import com.caregiver.carelogservice.event.CareLogCreatedEvent;
import com.caregiver.carelogservice.model.CareLog;
import com.caregiver.carelogservice.model.Category;
import com.caregiver.carelogservice.repository.CareLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class CareLogService {

    private final CareLogRepository careLogRepository;
    private final KafkaTemplate<String, CareLogCreatedEvent> kafkaTemplate;

    public void createCareLog(CareLogRequest careLogRequest, String authorKeycloakId, String authorEmail) {
        CareLog careLog = CareLog.builder()
                .category(careLogRequest.getCategory())
                .description(careLogRequest.getDescription())
                .authorKeycloakId(authorKeycloakId)
                .authorEmail(authorEmail)
                .build();

        careLogRepository.save(careLog);
        kafkaTemplate.send("notificationTopic", new CareLogCreatedEvent(careLog.getId()));
        log.info("CareLog {} was saved", careLog.getId());
    }

    //sorted by most recent create date: findAllByOrderByCreatedAtDesc
    public List<CareLogResponse> getAllCareLogs() {
        List<CareLog> careLogs = careLogRepository.findAllByOrderByCreatedAtDesc();
        return careLogs.stream().map(this::mapToCareLogResponse).toList();
    }

    // Logs from the last `days` days, newest first. ai-service uses this so it never pulls the whole history.
    public List<CareLogResponse> getCareLogsFromLastDays(int days) {
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS);
        List<CareLog> careLogs = careLogRepository.findByCreatedAtAfterOrderByCreatedAtDesc(cutoff);
        return careLogs.stream().map(this::mapToCareLogResponse).toList();
    }

    private CareLogResponse mapToCareLogResponse(CareLog carelog) {
        return CareLogResponse.builder()
                .id(carelog.getId())
                .category(carelog.getCategory())
                .description(carelog.getDescription())
                .authorKeycloakId(carelog.getAuthorKeycloakId())
                .authorEmail(carelog.getAuthorEmail())
                .createdAt(carelog.getCreatedAt())
                .modifiedAt(carelog.getModifiedAt())
                .build();
    }

}
