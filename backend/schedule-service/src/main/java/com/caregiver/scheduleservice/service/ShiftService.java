package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.dto.UserResponse;
import com.caregiver.scheduleservice.event.ShiftCreatedEvent;
import com.caregiver.scheduleservice.exceptions.ShiftNotFoundException;
import com.caregiver.scheduleservice.exceptions.UserNotFoundException;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.model.Shift;
import com.caregiver.scheduleservice.repository.AvailabilityRepository;
import com.caregiver.scheduleservice.repository.ShiftRepository;
import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.DayOfWeek;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShiftService {

    private final ShiftRepository shiftRepository;
    private final WebClient.Builder webclientBuilder;
    private final AvailabilityRepository availabilityRepository;
    private final Tracer tracer;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    //manager's deal with shifts
    //manager can create a shift and assign a caregiver to it
    public String createShift(ShiftRequest shiftRequest) {

        // convert to day of the week
        DayOfWeek day = shiftRequest.getDate().getDayOfWeek();

        // Check if user exists; a 404 from user-service becomes UserNotFoundException (404 via GlobalControllerAdvice)
        UserResponse user = webclientBuilder.build().get()
                .uri("http://user-service/api/user/{id}", shiftRequest.getUserId())
                .retrieve()
                .onStatus(status -> status.value() == 404, response ->
                        Mono.error(new UserNotFoundException("User " + shiftRequest.getUserId() + " not found")))
                .bodyToMono(UserResponse.class)
                .block(); // webclient makes a synchronous request with this

        // check the shift falls inside the caregiver's availability for that day
        String verifiedKeycloakId = user.getKeycloakId(); // should be caught by advice
        Availability availability = availabilityRepository
                .findByKeycloakIdAndDay(verifiedKeycloakId, day)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "User is not available on this day"));

        // check time range
        boolean valid =
                !shiftRequest.getStart().isBefore(availability.getStart()) &&
                        !shiftRequest.getEnd().isAfter(availability.getEnd());

        if (!valid) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Shift time is outside caregiver availability"
            );
        }

        List<Shift> existingShifts = shiftRepository.findByUserIdAndDate(shiftRequest.getUserId(), shiftRequest.getDate());

        boolean overlaps = existingShifts.stream().anyMatch(s ->
                shiftRequest.getStart().isBefore(s.getEnd()) && s.getStart().isBefore(shiftRequest.getEnd())
        );

        if (overlaps) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Shift overlaps with an existing scheduled shift");
        }

        Shift shift = Shift.builder()
                .userId(shiftRequest.getUserId())
                .keycloakId(verifiedKeycloakId)
                .date(shiftRequest.getDate())
                .start(shiftRequest.getStart())
                .end(shiftRequest.getEnd())
                .build();
        shiftRepository.save(shift);
        kafkaTemplate.send("notificationTopic", new ShiftCreatedEvent(
                shift.getId(), user.getEmail(), shift.getDate(), shift.getStart(), shift.getEnd()));
        log.info("Shift {} was saved", shift.getId());
        return "Shift created successfully";
    }

    public List<ShiftResponse> getAllShifts() {
        List<Shift> shifts = shiftRepository.findAll();
        return shifts.stream().map(this::mapToShiftResponse).toList();
    }


    public void deleteShift(Integer id) {
        if (!shiftRepository.existsById(id)) {
            throw new ShiftNotFoundException("Shift not found");
        }
        shiftRepository.deleteById(id);
        log.info("Shift {} deleted", id);
    }


    private ShiftResponse mapToShiftResponse(Shift shift) {
        return ShiftResponse.builder()
                .id(shift.getId())
                .userId(shift.getUserId())
                .keycloakId(shift.getKeycloakId())
                .date(shift.getDate())
                .start(shift.getStart())
                .end(shift.getEnd())
                .build();
    }

    public List<ShiftResponse> getShiftsByKeycloakId(String kId) {
        return shiftRepository.findByKeycloakId(kId)
                .stream()
                .map(this::mapToShiftResponse)
                .toList();
    }
}
