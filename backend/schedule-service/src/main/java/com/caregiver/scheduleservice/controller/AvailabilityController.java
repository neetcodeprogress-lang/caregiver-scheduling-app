package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.service.AvailabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;

@RestController
@RequestMapping("/api/availability")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;
    private final WebClient webclient;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void createAvailability(@RequestBody AvailabilityRequest availabilityRequest) {
        availabilityService.createAvailability(availabilityRequest);
    }

    //would I ever want all availabilities? does that make sense?
    // rn it doesn't so imma not do it
    //I will implement it if



}
