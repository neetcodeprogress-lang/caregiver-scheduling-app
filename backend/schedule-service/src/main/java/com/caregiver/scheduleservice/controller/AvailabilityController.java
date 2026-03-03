package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.AvailabilityRequest;
import com.caregiver.scheduleservice.dto.AvailabilityResponse;
import com.caregiver.scheduleservice.exceptions.UserForbiddenException;
import com.caregiver.scheduleservice.model.Availability;
import com.caregiver.scheduleservice.service.AvailabilityService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
//import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/schedule/availability")
@RequiredArgsConstructor
@Slf4j
//@CrossOrigin(origins = "http://localhost:3001")
public class AvailabilityController {

    private final AvailabilityService availabilityService;
//    private final WebClient webclient;


    //TODO: Either reformat to adjust for keycloakid(X-User-Id) or just use the below and remove
//    @PostMapping
//    @ResponseStatus(HttpStatus.CREATED)
//    @CircuitBreaker(name = "user", fallbackMethod = "fallbackMethod")
//    @TimeLimiter(name = "user")
//    public CompletableFuture<String> setAvailability(@RequestBody AvailabilityRequest availabilityRequest) {
//        return CompletableFuture.supplyAsync(() -> availabilityService.createAvailability(availabilityRequest));
//    }

    @PostMapping("/batch")
    @ResponseStatus(HttpStatus.OK)
    @CircuitBreaker(name = "user", fallbackMethod = "fallbackBatch")
    @TimeLimiter(name = "user") //fyi: when using @TimeLimiter, the return type must be CompletableFuture
    public CompletableFuture<Void> saveBatch(@RequestBody List<AvailabilityRequest> batch,
                                             @RequestHeader("X-User-Id") String kId) {
        return CompletableFuture.runAsync(() -> availabilityService.saveFullWeek(batch, kId));
    }

    public CompletableFuture<Void> fallbackBatch(List<AvailabilityRequest> batch,
                                                 String kId,
                                                 RuntimeException e) {
        return CompletableFuture.runAsync(() -> {
            log.error("Fallback triggered for user {}. Reason: {}", kId, e.getMessage());
        });
    }


    @GetMapping()
    @ResponseStatus(HttpStatus.OK)
    public void getAllAvailability() {
        availabilityService.getAllAvailability();
    }

    // Intended to be used by manager to see users availability
    @GetMapping("/{userId}")
    @ResponseStatus(HttpStatus.OK)
    public List<AvailabilityResponse> getUserAvailability(
            @PathVariable Integer userId,
            @RequestHeader("X-User-Title") String title) {

        //check if user is manager, if not, they cannot retrieve data regarding availability
        if (!title.equalsIgnoreCase("MANAGER")) {
            throw new UserForbiddenException("Only Managers can view other users");
        }

        return availabilityService.getAvailability(userId);
    }

    //used by caregiver to see their own availability
    @GetMapping("/me")
    @ResponseStatus(HttpStatus.OK)
    public List<AvailabilityResponse> getMyAvailability(@RequestHeader("X-User-Id") String keycloakId) {
        return availabilityService.getAvailabilityByKeycloakId(keycloakId);
    }
}
