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

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/schedule/availability")
@RequiredArgsConstructor
@Slf4j
public class AvailabilityController {

    private final AvailabilityService availabilityService;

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


    // Everyone's availability, for managers building a schedule
    @GetMapping()
    @ResponseStatus(HttpStatus.OK)
    public List<AvailabilityResponse> getAllAvailability(@RequestHeader("X-User-Title") String title) {
        if (!"MANAGER".equalsIgnoreCase(title)) {
            throw new UserForbiddenException("Only Managers can view everyone's availability");
        }
        return availabilityService.getAllAvailability();
    }

    // Intended to be used by manager to see users availability.
    // Looked up by Keycloak id because that's the one the server sets when availability is saved.
    @GetMapping("/{keycloakId}")
    @ResponseStatus(HttpStatus.OK)
    public List<AvailabilityResponse> getUserAvailability(
            @PathVariable String keycloakId,
            @RequestHeader("X-User-Title") String title) {

        //check if user is manager, if not, they cannot retrieve data regarding availability
        if (!title.equalsIgnoreCase("MANAGER")) {
            throw new UserForbiddenException("Only Managers can view other users");
        }

        return availabilityService.getAvailability(keycloakId);
    }

    //used by caregiver to see their own availability
    @GetMapping("/me")
    @ResponseStatus(HttpStatus.OK)
    public List<AvailabilityResponse> getMyAvailability(@RequestHeader("X-User-Id") String keycloakId) {
        return availabilityService.getAvailabilityByKeycloakId(keycloakId);
    }
}
