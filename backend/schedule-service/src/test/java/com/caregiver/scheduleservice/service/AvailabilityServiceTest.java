package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.event.AvailabilityCreatedEvent;
import com.caregiver.scheduleservice.exceptions.AvailabilityNotFoundException;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.repository.AvailabilityRepository;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AvailabilityService. Everything it depends on is a Mockito mock;
 * {@code @InjectMocks} builds the service with those mocks through its constructor.
 */
@ExtendWith(MockitoExtension.class)
class AvailabilityServiceTest {

    private static final int USER_ID = 7;
    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    @Mock private AvailabilityRepository availabilityRepository;
    @Mock private Tracer tracer;
    @Mock private WebClient.Builder webClientBuilder;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks private AvailabilityService availabilityService;

    // ---------- reads ----------

    @Test
    void getAvailability_userHasAvailability_returnsMappedResponses() {
        // Arrange
        when(availabilityRepository.findAllByUserId(USER_ID))
                .thenReturn(List.of(availability(DayOfWeek.MONDAY, 8, 17)));

        // Act
        List<AvailabilityResponse> result = availabilityService.getAvailability(USER_ID);

        // Assert
        assertThat(result).containsExactly(AvailabilityResponse.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID)
                .day(DayOfWeek.MONDAY).start(LocalTime.of(8, 0)).end(LocalTime.of(17, 0))
                .build());
    }

    @Test
    void getAvailability_userHasNone_throwsNotFound() {
        // Arrange
        when(availabilityRepository.findAllByUserId(USER_ID)).thenReturn(List.of());

        // Act
        Throwable thrown = catchThrowable(() -> availabilityService.getAvailability(USER_ID));

        // Assert
        assertThat(thrown)
                .isInstanceOf(AvailabilityNotFoundException.class)
                .hasMessageContaining("7");
    }

    @Test
    void getAllAvailability_returnsEveryRowFromTheRepository() {
        // Arrange
        List<Availability> rows = List.of(availability(DayOfWeek.MONDAY, 8, 17), availability(DayOfWeek.TUESDAY, 9, 13));
        when(availabilityRepository.findAll()).thenReturn(rows);

        // Act
        List<AvailabilityResponse> result = availabilityService.getAllAvailability();

        // Assert
        assertThat(result).extracting(AvailabilityResponse::getDay)
                .containsExactly(DayOfWeek.MONDAY, DayOfWeek.TUESDAY);
    }

    @Test
    void getAvailabilityByKeycloakId_noRows_returnsEmptyListInsteadOfThrowing() {
        // Arrange
        when(availabilityRepository.findByKeycloakId(KEYCLOAK_ID)).thenReturn(List.of());

        // Act
        List<AvailabilityResponse> result = availabilityService.getAvailabilityByKeycloakId(KEYCLOAK_ID);

        // Assert
        assertThat(result).isEmpty();
    }

    // ---------- putAvailability (insert or update one day) ----------

    @Test
    void putAvailability_dayAlreadySet_updatesTheExistingRow() {
        // Arrange
        Availability existing = availability(DayOfWeek.MONDAY, 8, 17);
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY))
                .thenReturn(Optional.of(existing));
        when(availabilityRepository.save(any(Availability.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        Availability result = availabilityService.putAvailability(request(DayOfWeek.MONDAY, 10, 14), KEYCLOAK_ID);

        // Assert: same row (same id), new times
        assertThat(result).isSameAs(existing);
        assertThat(result.getId()).isEqualTo(1);
        assertThat(result.getStart()).isEqualTo(LocalTime.of(10, 0));
        assertThat(result.getEnd()).isEqualTo(LocalTime.of(14, 0));
    }

    @Test
    void putAvailability_dayNotSetYet_insertsANewRowForThatCaregiver() {
        // Arrange
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.FRIDAY))
                .thenReturn(Optional.empty());
        when(availabilityRepository.save(any(Availability.class))).thenAnswer(inv -> inv.getArgument(0));

        // Act
        availabilityService.putAvailability(request(DayOfWeek.FRIDAY, 9, 12), KEYCLOAK_ID);

        // Assert
        ArgumentCaptor<Availability> saved = ArgumentCaptor.forClass(Availability.class);
        verify(availabilityRepository).save(saved.capture());
        assertThat(saved.getValue().getId()).isNull(); // new row: the database assigns the id
        assertThat(saved.getValue().getKeycloakId()).isEqualTo(KEYCLOAK_ID);
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getDay()).isEqualTo(DayOfWeek.FRIDAY);
        assertThat(saved.getValue().getStart()).isEqualTo(LocalTime.of(9, 0));
        assertThat(saved.getValue().getEnd()).isEqualTo(LocalTime.of(12, 0));
    }

    // ---------- saveFullWeek ----------

    @Test
    void saveFullWeek_daysWithAndWithoutTimes_savesFilledDaysDeletesClearedDaysAndPublishesOneEvent() {
        // Arrange: Monday has times (save), Tuesday was cleared and exists (delete)
        Availability oldTuesday = availability(DayOfWeek.TUESDAY, 9, 13);
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY)).thenReturn(Optional.empty());
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.TUESDAY)).thenReturn(Optional.of(oldTuesday));
        when(availabilityRepository.save(any(Availability.class))).thenAnswer(inv -> inv.getArgument(0));

        List<AvailabilityRequest> week = List.of(
                request(DayOfWeek.MONDAY, 8, 17),
                clearedDay(DayOfWeek.TUESDAY));

        // Act
        availabilityService.saveFullWeek(week, KEYCLOAK_ID);

        // Assert
        verify(availabilityRepository).save(any(Availability.class));
        verify(availabilityRepository).delete(oldTuesday);
        verify(kafkaTemplate).send("notificationTopic", new AvailabilityCreatedEvent(KEYCLOAK_ID));
    }

    @Test
    void saveFullWeek_onlyEmptyDaysThatDoNotExist_changesNothingAndPublishesNothing() {
        // Arrange
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.SUNDAY)).thenReturn(Optional.empty());

        // Act
        availabilityService.saveFullWeek(List.of(clearedDay(DayOfWeek.SUNDAY)), KEYCLOAK_ID);

        // Assert
        verify(availabilityRepository, never()).save(any());
        verify(availabilityRepository, never()).delete(any());
        verifyNoInteractions(kafkaTemplate);
    }

    // ---------- helpers ----------

    private static Availability availability(DayOfWeek day, int startHour, int endHour) {
        return Availability.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID)
                .day(day).start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
    }

    private static AvailabilityRequest request(DayOfWeek day, int startHour, int endHour) {
        return AvailabilityRequest.builder()
                .userId(USER_ID).day(day)
                .start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
    }

    /** A day the caregiver left empty in the weekly form (no start/end). */
    private static AvailabilityRequest clearedDay(DayOfWeek day) {
        return AvailabilityRequest.builder().userId(USER_ID).day(day).build();
    }
}
