package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.exceptions.UserForbiddenException;
import com.caregiver.scheduleservice.service.ShiftService;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;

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

    // Called by the circuit breaker when createShift fails. Resilience4j finds it by name, and its parameters
    // must be createShift's parameters plus the error. Only "can't reach user-service" errors become a 503;
    // anything else (403, 400, 404, 409) is rethrown so the client still gets the real answer.
    public CompletableFuture<String> fallbackMethod(ShiftRequest shiftRequest, String title, Throwable error) throws Throwable {
        if (isUserServiceUnavailable(error)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User service is unavailable, try again later");
        }
        throw error;
    }

    private static boolean isUserServiceUnavailable(Throwable error) {
        return error instanceof CallNotPermittedException      // circuit is open after too many failures
                || error instanceof TimeoutException           // user-service took longer than the time limit
                || error instanceof WebClientRequestException  // couldn't connect to user-service
                || (error instanceof WebClientResponseException e && e.getStatusCode().is5xxServerError());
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
