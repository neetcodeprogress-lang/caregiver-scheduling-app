package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.dto.UserResponse;
import com.caregiver.scheduleservice.event.AvailabilityCreatedEvent;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.repository.AvailabilityRepository;
import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AvailabilityService {

    private final AvailabilityRepository availabilityRepository;
    private final Tracer tracer;
    private final WebClient.Builder webclientBuilder;
    private final KafkaTemplate kafkaTemplate;


    /**
     * Caregiver can set their own availability.
     * @param availabilityRequest the availability request
     */
    public String createAvailability(AvailabilityRequest availabilityRequest) {

        // Check if user exists
        try {
            webclientBuilder.build().get()
                    .uri("http://user-service/api/user/{id}", availabilityRequest.getUserId())
                    .retrieve()
                    .bodyToMono(UserResponse.class)
                    .block(); // webclient makes a synchronous request with this
        } catch (WebClientResponseException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User does not exist");
        }


        Availability availability = Availability.builder()
                .userId(availabilityRequest.getUserId())
                .day(availabilityRequest.getDay())
                .start(availabilityRequest.getStart())
                .end(availabilityRequest.getEnd())
                .build();

        availabilityRepository.save(availability);
        kafkaTemplate.send("notificationTopic", new AvailabilityCreatedEvent(availability.getId()));
        log.info("Availability {} was saved", availability.getId());
        return "Availability successfully saved";
    }


    //manager and caregiver can get the availability

    //TODO #2: Change getAvailability exception to a custmo one, also make controller advice
    /**
     * Manager or Caregiver can get the caregiver's availability by id.
     * @param userId -> The userId
     */
    public List<AvailabilityResponse> getAvailability(Integer userId) {
        List<Availability> list = availabilityRepository.findAllByUserId(userId);

        if (list.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No availability found for user " + userId);
        }

        return list.stream()
                .map(this::mapToAvailabilityResponse)
                .toList();
    }


    /**
     * Manager can get all availabilities (so that they can create a schedule)
     * @return A list of availabilities
     */
    public List<Availability> getAllAvailability() {
        return availabilityRepository.findAll();
    }

    private AvailabilityResponse mapToAvailabilityResponse(Availability a) {
        return AvailabilityResponse.builder()
                .id(a.getId())
                .userId(a.getUserId())
                .day(a.getDay())
                .start(a.getStart())
                .end(a.getEnd())
                .build();
    }

}
