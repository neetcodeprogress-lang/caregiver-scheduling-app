package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.exceptions.UserForbiddenException;
import com.caregiver.scheduleservice.service.ShiftService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/schedule/shift")
@RequiredArgsConstructor
public class ShiftController {

    private final ShiftService shiftService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @CircuitBreaker(name = "user", fallbackMethod = "fallbackMethod")
    @TimeLimiter(name = "user")
    public CompletableFuture<String> createShift(@RequestBody ShiftRequest shiftRequest,
                                                 @RequestHeader("X-User-Title") String title) {
        requireManager(title, "Only Managers can schedule shifts");
        return CompletableFuture.supplyAsync(() -> shiftService.createShift(shiftRequest));

    }

    public CompletableFuture<String> fallbackMethod(ShiftRequest shiftRequest, RuntimeException runtimeException) {
        return CompletableFuture.supplyAsync(() -> "Oops, something went wrong. Try again later.");
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<ShiftResponse> getAllShifts(@RequestHeader("X-User-Title") String title) {
        requireManager(title, "Only Managers can view all shifts");
        return shiftService.getAllShifts();
    }

    // CAREGIVER get
    @GetMapping("/me")
    public List<ShiftResponse> getMyShifts(@RequestHeader("X-User-Id") String kId) {
        return shiftService.getShiftsByKeycloakId(kId);
    }

    //manager delete
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteShift(@PathVariable Integer id,
                            @RequestHeader("X-User-Title") String title) {
        requireManager(title, "Only Managers can delete shifts");
        shiftService.deleteShift(id);
    }

    // X-User-Title is set by the gateway from the Keycloak token, so it can be trusted here
    private static void requireManager(String title, String message) {
        if (!"MANAGER".equalsIgnoreCase(title)) {
            throw new UserForbiddenException(message);
        }
    }
}
