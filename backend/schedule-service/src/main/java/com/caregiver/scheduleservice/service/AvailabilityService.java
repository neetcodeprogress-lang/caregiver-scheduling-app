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

import org.springframework.transaction.annotation.Transactional;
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

    //TODO: Either reformat to adjust for keycloakid(X-User-Id) or just use the below and remove
//    /**
//     * Caregiver can set their own availability.
//     * @param availabilityRequest the availability request
//     */
//    public String createAvailability(AvailabilityRequest availabilityRequest) {
//
//        // Check if user exists; exception handled by global exception advice
//            webclientBuilder.build().get()
//                    .uri("http://user-service/api/user/{id}", availabilityRequest.getUserId())
//                    .retrieve()
//                    .bodyToMono(UserResponse.class)
//                    .block(); // webclient makes a synchronous request with this
//
//
//        Availability availability = Availability.builder()
//                .userId(availabilityRequest.getUserId())
//                .day(availabilityRequest.getDay())
//                .start(availabilityRequest.getStart())
//                .end(availabilityRequest.getEnd())
//                .build();
//
//        availabilityRepository.save(availability);
//        kafkaTemplate.send("notificationTopic", new AvailabilityCreatedEvent(availability.getId()));
//        log.info("Availability {} was saved", availability.getId());
//        return "Availability successfully saved";
//    }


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

    public List<AvailabilityResponse> getAvailabilityByKeycloakId(String kId) {
        List<Availability> list = availabilityRepository.findByKeycloakId(kId);
        return list.stream()
                .map(this::mapToAvailabilityResponse)
                .toList();
    }

    //put
    public Availability putAvailability(AvailabilityRequest request, String kId) {
        // Look for existing record for this user on this specific day
        return availabilityRepository.findByKeycloakIdAndDay(kId, request.getDay())
                .map(existing -> {
                    // update existing record
                    existing.setStart(request.getStart());
                    existing.setEnd(request.getEnd());
                    return availabilityRepository.save(existing);
                })
                .orElseGet(() -> {
                    //insert new record
                    Availability newAvail = Availability.builder()
                            .keycloakId(kId)
                            .userId(request.getUserId())
                            .day(request.getDay())
                            .start(request.getStart())
                            .end(request.getEnd())
                            .build();
                    return availabilityRepository.save(newAvail);
                });
    }

    //save full week at a time, or rather save the list of days
    @Transactional
    public void saveFullWeek(List<AvailabilityRequest> requests, String kId) {
        boolean changed = false;
        for (AvailabilityRequest req : requests) {
            if (req.getStart() != null && req.getEnd() != null) {
                // Update or create if they provided times
                putAvailability(req, kId);
                changed = true;
            } else {
                // Delete if they cleared the times / set them to be emtpy / were initially emtpy
                Optional<Availability> existing = availabilityRepository.findByKeycloakIdAndDay(kId, req.getDay());
                if (existing.isPresent()) {
                    availabilityRepository.delete(existing.get());
                    changed = true;
                }
            }
        }
        if(changed) {
            kafkaTemplate.send("notificationTopic", new AvailabilityCreatedEvent(kId));
            log.info("Batch update for user {} synced to Kafka", kId);
        }
    }

    private AvailabilityResponse mapToAvailabilityResponse(Availability a) {
        return AvailabilityResponse.builder()
                .id(a.getId())
                .userId(a.getUserId())
                .keycloakId(a.getKeycloakId())
                .day(a.getDay())
                .start(a.getStart())
                .end(a.getEnd())
                .build();
    }
}
