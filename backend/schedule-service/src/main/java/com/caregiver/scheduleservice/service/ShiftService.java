package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.dto.UserResponse;
import com.caregiver.scheduleservice.event.ShiftCreatedEvent;
import com.caregiver.scheduleservice.exceptions.ShiftNotFoundException;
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
    private final KafkaTemplate kafkaTemplate;

    //manager's deal with shifts
    //manager can create a shift and assign a caregiver to it
    public String createShift(ShiftRequest shiftRequest) {

        // convert to day of the week
        DayOfWeek day = shiftRequest.getDate().getDayOfWeek();

        // Check if user exists; exception handled by global exception advice
        UserResponse user = webclientBuilder.build().get()
                .uri("http://user-service/api/user/{id}", shiftRequest.getUserId())
                .retrieve()
                .bodyToMono(UserResponse.class)
                .block(); // webclient makes a synchronous request with this

        // check if place im trying to make a shift at is actually
        // a part of their availability


//        // get all availability rows for that user
//        List<Availability> availabilityList =
//                availabilityRepository.findAllByUserId(shiftRequest.getUserId());
//
//        // filter to matching day
//        Availability availabilityForDay = availabilityList.stream()
//                .filter(a -> a.getDay() == day)
//                .findFirst()
//                .orElseThrow(() -> new ResponseStatusException(
//                        HttpStatus.BAD_REQUEST,
//                        "Caregiver has no availability on " + day
//                ));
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
        kafkaTemplate.send("notificationTopic", new ShiftCreatedEvent(shift.getId(), user.getPhoneNumber()));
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
