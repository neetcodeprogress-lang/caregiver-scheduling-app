package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.event.ShiftCreatedEvent;
import com.caregiver.scheduleservice.exceptions.ShiftNotFoundException;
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
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for ShiftService: no Spring, no database, no Kafka.
 * Repositories and Kafka are Mockito mocks. The call to user-service goes through a real
 * WebClient whose network layer is replaced by a stub (see {@link #userServiceReturns}).
 */
@ExtendWith(MockitoExtension.class)
class ShiftServiceTest {

    private static final LocalDate A_MONDAY = LocalDate.of(2026, 12, 7);
    private static final int USER_ID = 7;
    private static final String KEYCLOAK_ID = "kc-caregiver-1";
    private static final String PHONE = "+15550001111";

    @Mock private ShiftRepository shiftRepository;
    @Mock private AvailabilityRepository availabilityRepository;
    @Mock private Tracer tracer;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;

    /** URL that ShiftService called on user-service, captured by the stub. */
    private final AtomicReference<URI> requestedUrl = new AtomicReference<>();

    private ShiftService shiftService;

    @BeforeEach
    void setUp() {
        // Default: user-service finds the caregiver. Tests that need a 404 override this.
        shiftService = serviceWithUserService(userServiceReturns(HttpStatus.OK, """
                {"id": 7, "keycloakId": "kc-caregiver-1", "email": "cg@example.com",
                 "title": "CAREGIVER", "phoneNumber": "+15550001111"}
                """));
    }

    // ---------- createShift: happy paths ----------

    @Test
    void createShift_insideAvailability_savesShiftAndPublishesEvent() {
        // Arrange
        caregiverIsAvailable(LocalTime.of(8, 0), LocalTime.of(17, 0));
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY)).thenReturn(List.of());
        when(shiftRepository.save(any(Shift.class))).thenAnswer(inv -> {
            Shift saved = inv.getArgument(0);
            saved.setId(42); // the database would assign the id
            return saved;
        });

        // Act
        String result = shiftService.createShift(shiftRequest(LocalTime.of(9, 0), LocalTime.of(12, 0)));

        // Assert
        assertThat(result).isEqualTo("Shift created successfully");
        assertThat(requestedUrl.get().toString()).isEqualTo("http://user-service/api/user/7");

        ArgumentCaptor<Shift> savedShift = ArgumentCaptor.forClass(Shift.class);
        verify(shiftRepository).save(savedShift.capture());
        assertThat(savedShift.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(savedShift.getValue().getKeycloakId()).isEqualTo(KEYCLOAK_ID); // comes from user-service, not the request
        assertThat(savedShift.getValue().getDate()).isEqualTo(A_MONDAY);
        assertThat(savedShift.getValue().getStart()).isEqualTo(LocalTime.of(9, 0));
        assertThat(savedShift.getValue().getEnd()).isEqualTo(LocalTime.of(12, 0));

        verify(kafkaTemplate).send("notificationTopic", new ShiftCreatedEvent(42, PHONE));
    }

    @Test
    void createShift_exactlyMatchingAvailability_isAllowed() {
        // Arrange: the shift starts and ends on the availability boundaries
        caregiverIsAvailable(LocalTime.of(8, 0), LocalTime.of(17, 0));
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY)).thenReturn(List.of());

        // Act
        String result = shiftService.createShift(shiftRequest(LocalTime.of(8, 0), LocalTime.of(17, 0)));

        // Assert
        assertThat(result).isEqualTo("Shift created successfully");
        verify(shiftRepository).save(any(Shift.class));
    }

    @Test
    void createShift_backToBackWithExistingShift_isAllowed() {
        // Arrange: an existing 9-12 shift; the new one starts exactly when it ends
        caregiverIsAvailable(LocalTime.of(8, 0), LocalTime.of(17, 0));
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY))
                .thenReturn(List.of(existingShift(LocalTime.of(9, 0), LocalTime.of(12, 0))));

        // Act
        String result = shiftService.createShift(shiftRequest(LocalTime.of(12, 0), LocalTime.of(15, 0)));

        // Assert
        assertThat(result).isEqualTo("Shift created successfully");
        verify(shiftRepository).save(any(Shift.class));
    }

    // ---------- createShift: rejected ----------

    @Test
    void createShift_noAvailabilityThatDay_throwsBadRequestAndSavesNothing() {
        // Arrange
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY))
                .thenReturn(Optional.empty());

        // Act
        Throwable thrown = catchThrowable(() ->
                shiftService.createShift(shiftRequest(LocalTime.of(9, 0), LocalTime.of(12, 0))));

        // Assert
        assertStatus(thrown, HttpStatus.BAD_REQUEST);
        verify(shiftRepository, never()).save(any());
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void createShift_startsBeforeAvailability_throwsBadRequest() {
        // Arrange
        caregiverIsAvailable(LocalTime.of(8, 0), LocalTime.of(17, 0));

        // Act
        Throwable thrown = catchThrowable(() ->
                shiftService.createShift(shiftRequest(LocalTime.of(7, 30), LocalTime.of(12, 0))));

        // Assert
        assertStatus(thrown, HttpStatus.BAD_REQUEST);
        verify(shiftRepository, never()).save(any());
    }

    @Test
    void createShift_endsAfterAvailability_throwsBadRequest() {
        // Arrange
        caregiverIsAvailable(LocalTime.of(8, 0), LocalTime.of(17, 0));

        // Act
        Throwable thrown = catchThrowable(() ->
                shiftService.createShift(shiftRequest(LocalTime.of(13, 0), LocalTime.of(17, 30))));

        // Assert
        assertStatus(thrown, HttpStatus.BAD_REQUEST);
        verify(shiftRepository, never()).save(any());
    }

    @Test
    void createShift_overlapsExistingShift_throwsConflictAndSavesNothing() {
        // Arrange: an existing 9-12 shift; the new one is 11-14
        caregiverIsAvailable(LocalTime.of(8, 0), LocalTime.of(17, 0));
        when(shiftRepository.findByUserIdAndDate(USER_ID, A_MONDAY))
                .thenReturn(List.of(existingShift(LocalTime.of(9, 0), LocalTime.of(12, 0))));

        // Act
        Throwable thrown = catchThrowable(() ->
                shiftService.createShift(shiftRequest(LocalTime.of(11, 0), LocalTime.of(14, 0))));

        // Assert
        assertStatus(thrown, HttpStatus.CONFLICT);
        verify(shiftRepository, never()).save(any());
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void createShift_userNotFoundInUserService_throwsAndSavesNothing() {
        // Arrange: user-service answers 404
        shiftService = serviceWithUserService(userServiceReturns(HttpStatus.NOT_FOUND,
                "{\"message\": \"User not found\"}"));

        // Act
        Throwable thrown = catchThrowable(() ->
                shiftService.createShift(shiftRequest(LocalTime.of(9, 0), LocalTime.of(12, 0))));

        // Assert: the WebClient error bubbles up (GlobalControllerAdvice turns it into a response)
        assertThat(thrown).isInstanceOf(WebClientResponseException.NotFound.class);
        verifyNoInteractions(availabilityRepository, kafkaTemplate);
        verify(shiftRepository, never()).save(any());
    }

    // ---------- reads and deletes ----------

    @Test
    void getAllShifts_mapsEveryShiftToAResponse() {
        // Arrange
        Shift shift = existingShift(LocalTime.of(9, 0), LocalTime.of(12, 0));
        when(shiftRepository.findAll()).thenReturn(List.of(shift));

        // Act
        List<ShiftResponse> result = shiftService.getAllShifts();

        // Assert
        assertThat(result).containsExactly(ShiftResponse.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID)
                .date(A_MONDAY).start(LocalTime.of(9, 0)).end(LocalTime.of(12, 0))
                .build());
    }

    @Test
    void getShiftsByKeycloakId_returnsOnlyThatCaregiversShifts() {
        // Arrange
        Shift shift = existingShift(LocalTime.of(9, 0), LocalTime.of(12, 0));
        when(shiftRepository.findByKeycloakId(KEYCLOAK_ID)).thenReturn(List.of(shift));

        // Act
        List<ShiftResponse> result = shiftService.getShiftsByKeycloakId(KEYCLOAK_ID);

        // Assert
        assertThat(result).singleElement()
                .satisfies(r -> assertThat(r.getKeycloakId()).isEqualTo(KEYCLOAK_ID));
    }

    @Test
    void deleteShift_existingShift_deletesIt() {
        // Arrange
        when(shiftRepository.existsById(1)).thenReturn(true);

        // Act
        shiftService.deleteShift(1);

        // Assert
        verify(shiftRepository).deleteById(1);
    }

    @Test
    void deleteShift_unknownShift_throwsNotFoundAndDeletesNothing() {
        // Arrange
        when(shiftRepository.existsById(99)).thenReturn(false);

        // Act
        Throwable thrown = catchThrowable(() -> shiftService.deleteShift(99));

        // Assert
        assertThat(thrown).isInstanceOf(ShiftNotFoundException.class);
        verify(shiftRepository, never()).deleteById(anyInt());
    }

    // ---------- helpers ----------

    private ShiftService serviceWithUserService(WebClient.Builder webClientBuilder) {
        return new ShiftService(shiftRepository, webClientBuilder, availabilityRepository, tracer, kafkaTemplate);
    }

    /**
     * A real WebClient.Builder whose "network" is a function: every request gets this status and body.
     * This avoids mocking WebClient's long fluent chain (get().uri().retrieve().bodyToMono()...).
     */
    private WebClient.Builder userServiceReturns(HttpStatus status, String json) {
        return WebClient.builder().exchangeFunction(request -> {
            requestedUrl.set(request.url());
            return Mono.just(ClientResponse.create(status)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(json)
                    .build());
        });
    }

    private void caregiverIsAvailable(LocalTime start, LocalTime end) {
        Availability availability = Availability.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID)
                .day(DayOfWeek.MONDAY).start(start).end(end)
                .build();
        when(availabilityRepository.findByKeycloakIdAndDay(KEYCLOAK_ID, DayOfWeek.MONDAY))
                .thenReturn(Optional.of(availability));
    }

    private static ShiftRequest shiftRequest(LocalTime start, LocalTime end) {
        return ShiftRequest.builder().userId(USER_ID).date(A_MONDAY).start(start).end(end).build();
    }

    private static Shift existingShift(LocalTime start, LocalTime end) {
        return Shift.builder()
                .id(1).userId(USER_ID).keycloakId(KEYCLOAK_ID)
                .date(A_MONDAY).start(start).end(end)
                .build();
    }

    private static void assertStatus(Throwable thrown, HttpStatus expected) {
        assertThat(thrown).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(expected));
    }
}
