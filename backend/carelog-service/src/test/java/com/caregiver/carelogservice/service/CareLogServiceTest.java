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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for CareLogService, with MongoDB and Kafka mocked. */
@ExtendWith(MockitoExtension.class)
class CareLogServiceTest {

    @Mock private CareLogRepository careLogRepository;
    @Mock private KafkaTemplate<String, CareLogCreatedEvent> kafkaTemplate;

    @InjectMocks private CareLogService careLogService;

    @Test
    void createCareLog_savesCategoryAndDescriptionAndPublishesEventWithSavedId() {
        // Arrange
        when(careLogRepository.save(any(CareLog.class))).thenAnswer(inv -> {
            CareLog saved = inv.getArgument(0);
            saved.setId("log-1"); // MongoDB would assign the id
            return saved;
        });
        CareLogRequest request = CareLogRequest.builder()
                .category(Category.FOOD).description("Ate half a bowl of oatmeal")
                .build();

        // Act
        careLogService.createCareLog(request);

        // Assert
        ArgumentCaptor<CareLog> saved = ArgumentCaptor.forClass(CareLog.class);
        verify(careLogRepository).save(saved.capture());
        assertThat(saved.getValue().getCategory()).isEqualTo(Category.FOOD);
        assertThat(saved.getValue().getDescription()).isEqualTo("Ate half a bowl of oatmeal");

        verify(kafkaTemplate).send("notificationTopic", new CareLogCreatedEvent("log-1"));
    }

    @Test
    void getAllCareLogs_keepsTheNewestFirstOrderFromTheRepository() {
        // Arrange: the repository query already sorts newest first; the service must keep that order
        CareLog newer = careLog("log-2", Category.SLEEP, Instant.parse("2026-11-26T20:00:00Z"));
        CareLog older = careLog("log-1", Category.FOOD, Instant.parse("2026-11-26T08:00:00Z"));
        when(careLogRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(newer, older));

        // Act
        List<CareLogResponse> result = careLogService.getAllCareLogs();

        // Assert
        assertThat(result).extracting(CareLogResponse::getId).containsExactly("log-2", "log-1");
        assertThat(result.get(0).getCategory()).isEqualTo(Category.SLEEP);
        assertThat(result.get(0).getCreatedAt()).isEqualTo(Instant.parse("2026-11-26T20:00:00Z"));
    }

    @Test
    void deleteAllCareLogs_deletesEverything() {
        // Arrange: nothing to set up

        // Act
        careLogService.deleteAllCareLogs();

        // Assert
        verify(careLogRepository).deleteAll();
    }

    private static CareLog careLog(String id, Category category, Instant createdAt) {
        return CareLog.builder()
                .id(id).category(category).description("test entry")
                .createdAt(createdAt).modifiedAt(createdAt)
                .build();
    }
}
