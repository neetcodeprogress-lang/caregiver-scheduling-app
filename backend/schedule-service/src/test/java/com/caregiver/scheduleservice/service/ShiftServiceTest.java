package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.event.ShiftCreatedEvent;
import com.caregiver.scheduleservice.exceptions.ShiftNotFoundException;
import com.caregiver.scheduleservice.exceptions.UserNotFoundException;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.model.Shift;
import com.caregiver.scheduleservice.repository.AvailabilityRepository;
import com.caregiver.scheduleservice.repository.ShiftRepository;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for ShiftService. The database and Kafka are replaced by fakes (Mockito "mocks"),
 * and user-service is replaced by a fake that always returns the same caregiver.
 *
 *   when(x).thenReturn(y)  ->  "when the service calls x, give it y"
 *   verify(fake).x(...)    ->  "check that the service called x with these values"
 *   ArgumentCaptor         ->  "catch the object the service passed to a fake, so we can check its fields"
 *                              (wrapped in the savedShift() helper at the bottom)
 */
@ExtendWith(MockitoExtension.class)
class ShiftServiceTest {

    private static final LocalDate A_MONDAY = LocalDate.of(2026, 12, 7);
    private static final int USER_ID = 7;
    private static final String KEYCLOAK_ID = "kc-caregiver-1";
    private static final String EMAIL = "cg@example.com";

    @Mock private ShiftRepository shiftRepository;
    @Mock private AvailabilityRepository availabilityRepository;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;
    @Mock private Tracer tracer; // not used by these tests, but the constructor needs it

    private ShiftService shiftService;

    @BeforeEach
    void setUp() {
        shiftService = new ShiftService(shiftRepository, fakeUserService(), availabilityRepository, tracer, kafkaTemplate);
    }

    @Test
    void createShift_insideAvailability_savesShiftAndSendsNotification() {
        // Arrange: available 8-17, no other shifts that day
        caregiverIsAvailable(8, 17);
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY)).thenReturn(List.of());

        // Act
        String result = shiftService.createShift(shiftRequest(9, 12));

        // Assert
        assertEquals("Shift created successfully", result);

        Shift saved = savedShift();
        assertEquals(KEYCLOAK_ID, saved.getKeycloakId()); // comes from user-service, not the request
        assertEquals(A_MONDAY, saved.getDate());
        assertEquals(LocalTime.of(9, 0), saved.getStart());
        assertEquals(LocalTime.of(12, 0), saved.getEnd());

        // The shift id is null because the fake database doesn't assign one
        verify(kafkaTemplate).send("notificationTopic", new ShiftCreatedEvent(
                null, EMAIL, A_MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0)));
    }

    @Test
    void createShift_rightAfterAnotherShift_isAllowed() {
        // Arrange: an existing 9-12 shift; the new one starts exactly at 12
        caregiverIsAvailable(8, 17);
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY)).thenReturn(List.of(existingShift(9, 12)));

        // Act
        String result = shiftService.createShift(shiftRequest(12, 15));

        // Assert
        assertEquals("Shift created successfully", result);
    }

    @Test
    void createShift_noAvailabilityThatDay_isRejected() {
        // Arrange
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> shiftService.createShift(shiftRequest(9, 12)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void createShift_outsideAvailableHours_isRejected() {
        // Arrange: available 8-17, shift asks for 7-12
        caregiverIsAvailable(8, 17);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> shiftService.createShift(shiftRequest(7, 12)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void createShift_overlapsAnotherShift_isRejected() {
        // Arrange: an existing 9-12 shift; the new one is 11-14
        caregiverIsAvailable(8, 17);
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY)).thenReturn(List.of(existingShift(9, 12)));

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> shiftService.createShift(shiftRequest(11, 14)));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test
    void createShift_unknownUser_throwsUserNotFound() {
        // Arrange: user-service answers 404 for this user id
        WebClient.Builder userServiceSays404 = WebClient.builder().exchangeFunction(request ->
                Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build()));
        shiftService = new ShiftService(shiftRepository, userServiceSays404, availabilityRepository, tracer, kafkaTemplate);

        // Act + Assert
        assertThrows(UserNotFoundException.class, () -> shiftService.createShift(shiftRequest(9, 12)));
    }

    @Test
    void deleteShift_unknownShift_throwsNotFound() {
        // Arrange
        when(shiftRepository.existsById(99)).thenReturn(false);

        // Act + Assert
        assertThrows(ShiftNotFoundException.class, () -> shiftService.deleteShift(99));
    }

    // ---------- helpers ----------

    private void caregiverIsAvailable(int startHour, int endHour) {
        Availability availability = Availability.builder()
                .keycloakId(KEYCLOAK_ID).day(DayOfWeek.MONDAY)
                .start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY)).thenReturn(Optional.of(availability));
    }

    private static ShiftRequest shiftRequest(int startHour, int endHour) {
        return ShiftRequest.builder()
                .userId(USER_ID).date(A_MONDAY)
                .start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
    }

    private static Shift existingShift(int startHour, int endHour) {
        return Shift.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID).date(A_MONDAY)
                .start(LocalTime.of(startHour, 0)).end(LocalTime.of(endHour, 0))
                .build();
    }

    /**
     * Returns the Shift that the service passed to shiftRepository.save(...), so a test can check its fields.
     *   1. Create a captor (a "catcher") for Shift objects.
     *   2. verify(...).save(captor.capture()) checks that save was called, and the captor keeps the Shift it was given.
     *   3. captor.getValue() hands that Shift back.
     */
    private Shift savedShift() {
        ArgumentCaptor<Shift> captor = ArgumentCaptor.forClass(Shift.class);
        verify(shiftRepository).save(captor.capture());
        return captor.getValue();
    }

    /** A WebClient that never touches the network: every call to user-service returns this caregiver. */
    private static WebClient.Builder fakeUserService() {
        String caregiverJson = """
                {"id": 7, "keycloakId": "kc-caregiver-1", "email": "cg@example.com",
                 "title": "CAREGIVER", "phoneNumber": "+15550001111"}
                """;
        return WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body(caregiverJson)
                        .build()));
    }
}
