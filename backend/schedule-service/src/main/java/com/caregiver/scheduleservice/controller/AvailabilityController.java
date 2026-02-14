package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.service.AvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
//import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;

@RestController
@RequestMapping("/api/availability")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;
//    private final WebClient webclient;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void setAvailability(@RequestBody AvailabilityRequest availabilityRequest) {
        availabilityService.createAvailability(availabilityRequest);
    }

    //Currently not implementing getAll as I don't see the point, but will do it l8r if needed
    //will need getAll since managers will want all available availabilities to make thier
    //schedule

    @GetMapping()
    @ResponseStatus(HttpStatus.OK)
    public void getAllAvailability() {
        availabilityService.getAllAvailability();
    }

    @GetMapping("/{userId}")
    @ResponseStatus(HttpStatus.OK)
    public AvailabilityResponse getAvailability(@PathVariable Integer userId) {
        return availabilityService.getAvailability(userId);
    }

}
