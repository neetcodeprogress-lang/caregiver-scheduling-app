package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.service.AvailabilityService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
//import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/schedule/availability")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:3001")
public class AvailabilityController {

    private final AvailabilityService availabilityService;
//    private final WebClient webclient;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @CircuitBreaker(name = "user", fallbackMethod = "fallbackMethod")
    @TimeLimiter(name = "user")
    public CompletableFuture<String> setAvailability(@RequestBody AvailabilityRequest availabilityRequest) {
        return CompletableFuture.supplyAsync(() -> availabilityService.createAvailability(availabilityRequest));
    }

    //maybe move to service? Seems like it is service logic
    public CompletableFuture<String> fallbackMethod(AvailabilityRequest availabilityRequest, RuntimeException runtimeException) {
        return CompletableFuture.supplyAsync(() -> "Oops, something went wrong. Try again later.");
    }

    @GetMapping()
    @ResponseStatus(HttpStatus.OK)
    public void getAllAvailability() {
        availabilityService.getAllAvailability();
    }

    @GetMapping("/{userId}")
    @ResponseStatus(HttpStatus.OK)
    public List<AvailabilityResponse> getAvailability(@PathVariable Integer userId) {
        return availabilityService.getAvailability(userId);
    }

}
