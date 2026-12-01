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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AvailabilityService. The database and Kafka are replaced by fakes (Mockito "mocks").
 *
 *   when(x).thenReturn(y)  ->  "when the service calls x, give it y"
 *   verify(fake).x(...)    ->  "check that the service called x with these values"
 *   ArgumentCaptor         ->  "catch the object the service passed to a fake, so we can check its fields"
 *                              (wrapped in the savedAvailability() helper at the bottom)
 */
@ExtendWith(MockitoExtension.class)
class AvailabilityServiceTest {

    private static final int USER_ID = 7;
    private static final String KEYCLOAK_ID = "kc-caregiver-1";

    @Mock private AvailabilityRepository availabilityRepository;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;
    @Mock private Tracer tracer;                       // not used by these tests,
    @Mock private WebClient.Builder webClientBuilder;  // but the constructor needs them
    @InjectMocks private AvailabilityService availabilityService;

    @Test
    void getAvailability_userHasNone_throwsNotFound() {
        // Arrange
        when(availabilityRepository.findAllByUserId(USER_ID)).thenReturn(List.of());

        // Act + Assert
        assertThrows(AvailabilityNotFoundException.class, () -> availabilityService.getAvailability(USER_ID));
    }

    @Test
    void getAllAvailability_returnsEveryRowAsAResponse() {
        // Arrange
        when(availabilityRepository.findAll()).thenReturn(List.of(
                availability(DayOfWeek.MONDAY, 8, 17),
                availability(DayOfWeek.TUESDAY, 9, 13)));

        // Act
        List<AvailabilityResponse> result = availabilityService.getAllAvailability();

        // Assert
        assertEquals(2, result.size());
        assertEquals(DayOfWeek.MONDAY, result.get(0).getDay());
        assertEquals(LocalTime.of(8, 0), result.get(0).getStart());
        assertEquals(DayOfWeek.TUESDAY, result.get(1).getDay());
    }

    @Test
    void putAvailability_dayAlreadySet_updatesThatRow() {
        // Arrange: Monday is already 8-17
        Availability monday = availability(DayOfWeek.MONDAY, 8, 17);
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY)).thenReturn(Optional.of(monday));

        // Act: change it to 10-14
        availabilityService.putAvailability(request(DayOfWeek.MONDAY, 10, 14), KEYCLOAK_ID);

        // Assert: the same row was updated and saved (no new row)
        assertEquals(LocalTime.of(10, 0), monday.getStart());
        assertEquals(LocalTime.of(14, 0), monday.getEnd());
        verify(availabilityRepository).save(monday);
    }

    @Test
    void saveFullWeek_savesFilledDaysDeletesClearedDaysAndSendsNotification() {
        // Arrange: Monday is new, Tuesday exists but the caregiver cleared it in the form
        Availability oldTuesday = availability(DayOfWeek.TUESDAY, 9, 13);
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY)).thenReturn(Optional.empty());
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.TUESDAY)).thenReturn(Optional.of(oldTuesday));

        AvailabilityRequest clearedTuesday = AvailabilityRequest.builder().userId(USER_ID).day(DayOfWeek.TUESDAY).build();

        // Act
        availabilityService.saveFullWeek(List.of(request(DayOfWeek.MONDAY, 8, 17), clearedTuesday), KEYCLOAK_ID);

        // Assert
        Availability saved = savedAvailability();
        assertEquals(DayOfWeek.MONDAY, saved.getDay());
        assertEquals(KEYCLOAK_ID, saved.getKeycloakId());

        verify(availabilityRepository).delete(oldTuesday);
        verify(kafkaTemplate).send("notificationTopic", new AvailabilityCreatedEvent(KEYCLOAK_ID));
    }

    // ---------- helpers ----------

    private static Availability availability(DayOfWeek day, int startHour, int endHour) {
        return Availability.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID).day(day)
                .start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
    }

    private static AvailabilityRequest request(DayOfWeek day, int startHour, int endHour) {
        return AvailabilityRequest.builder()
                .userId(USER_ID).day(day)
                .start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
    }

    /**
     * Returns the Availability that the service passed to availabilityRepository.save(...), so a test can check its fields.
     *   1. Create a captor (a "catcher") for Availability objects.
     *   2. verify(...).save(captor.capture()) checks that save was called, and the captor keeps the Availability it was given.
     *   3. captor.getValue() hands that Availability back.
     */
    private Availability savedAvailability() {
        ArgumentCaptor<Availability> captor = ArgumentCaptor.forClass(Availability.class);
        verify(availabilityRepository).save(captor.capture());
        return captor.getValue();
    }
}
