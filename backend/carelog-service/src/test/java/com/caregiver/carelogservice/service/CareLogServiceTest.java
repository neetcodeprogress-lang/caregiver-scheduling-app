package com.caregiver.carelogservice.service;

import com.caregiver.carelogservice.dto.CareLogRequest;
import com.caregiver.carelogservice.dto.CareLogResponse;
import com.caregiver.carelogservice.event.CareLogCreatedEvent;
import com.caregiver.carelogservice.model.CareLog;
import com.caregiver.carelogservice.model.Category;
import com.caregiver.carelogservice.repository.CareLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CareLogService. MongoDB and Kafka are replaced by fakes (Mockito "mocks").
 *
 *   when(x).thenReturn(y)  ->  "when the service calls x, give it y"
 *   verify(fake).x(...)    ->  "check that the service called x with these values"
 */
@ExtendWith(MockitoExtension.class)
class CareLogServiceTest {

    @Mock private CareLogRepository careLogRepository;                    // fake database
    @Mock private KafkaTemplate<String, CareLogCreatedEvent> kafkaTemplate; // fake message queue
    @InjectMocks private CareLogService careLogService;                   // real service, built with the fakes

    @Test
    void createCareLog_savesItAndSendsNotification() {
        // Arrange
        CareLogRequest request = CareLogRequest.builder()
                .category(Category.FOOD).description("Ate half a bowl of oatmeal")
                .build();

        // Act
        careLogService.createCareLog(request, "kc-caregiver-1", "caregiver@example.com");

        // Assert: the log records who wrote it
        verify(careLogRepository).save(CareLog.builder()
                .category(Category.FOOD).description("Ate half a bowl of oatmeal")
                .authorKeycloakId("kc-caregiver-1").authorEmail("caregiver@example.com")
                .build());
        // The id is null because the fake database doesn't assign one
        verify(kafkaTemplate).send("notificationTopic", new CareLogCreatedEvent(null));
    }

    @Test
    void getAllCareLogs_returnsEveryLog() {
        // Arrange
        when(careLogRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(
                CareLog.builder().id("log-2").category(Category.SLEEP)
                        .authorKeycloakId("kc-caregiver-1").authorEmail("caregiver@example.com").build(),
                CareLog.builder().id("log-1").category(Category.FOOD).build()));

        // Act
        List<CareLogResponse> result = careLogService.getAllCareLogs();

        // Assert
        assertEquals(2, result.size());
        assertEquals("log-2", result.get(0).getId());
        assertEquals(Category.SLEEP, result.get(0).getCategory());
        assertEquals("kc-caregiver-1", result.get(0).getAuthorKeycloakId());
        assertEquals("caregiver@example.com", result.get(0).getAuthorEmail());
    }

    @Test
    void getCareLogsFromLastDays_onlyAsksForLogsNewerThanTheCutoff() {
        // Arrange
        when(careLogRepository.findByCreatedAtAfterOrderByCreatedAtDesc(any())).thenReturn(List.of(
                CareLog.builder().id("log-3").category(Category.FOOD).build()));
        Instant before = Instant.now();

        // Act
        List<CareLogResponse> result = careLogService.getCareLogsFromLastDays(30);

        // Assert: the cutoff is 30 days before "now"
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(careLogRepository).findByCreatedAtAfterOrderByCreatedAtDesc(cutoff.capture());
        Instant expected = before.minus(30, ChronoUnit.DAYS);
        assertTrue(!cutoff.getValue().isBefore(expected) && cutoff.getValue().isBefore(expected.plusSeconds(5)),
                "cutoff should be about 30 days ago, was " + cutoff.getValue());
        assertEquals(1, result.size());
        assertEquals("log-3", result.get(0).getId());
    }
}
