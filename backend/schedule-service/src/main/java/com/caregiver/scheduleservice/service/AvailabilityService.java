package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.repository.AvailabilityRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AvailabilityService {

    private final AvailabilityRepository availabilityrepository;

    //caregivers can set their availability
    public void createAvailability(AvailabilityRequest availabilityRequest) {
        Availability availability = Availability.builder()
                .userId(availabilityRequest.getUserId())
                .day(availabilityRequest.getDay())
                .start(availabilityRequest.getStart())
                .end(availabilityRequest.getEnd())
                .build();

        availabilityrepository.save(availability);

        log.info("Availability {} was saved", availability.getId());
    }

    //manager and caregiver can get the availability

    /**
     * Manager or Caregiver can get the caregiver's availability by id.
     * @param id -> The userId
     */
    public Optional<Availability> getAvailability(Integer id) {
        return availabilityrepository.findById(id);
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
