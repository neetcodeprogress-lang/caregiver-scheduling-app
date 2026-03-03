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
//@CrossOrigin(origins = "http://localhost:3001")
public class ShiftController {

    private final ShiftService shiftService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @CircuitBreaker(name = "user", fallbackMethod = "fallbackMethod")
    @TimeLimiter(name = "user")
    public CompletableFuture<String> createShift(@RequestBody ShiftRequest shiftRequest,
                                                 @RequestHeader("X-User-Title") String title) {
        if (!title.equalsIgnoreCase("MANAGER")) {
            throw new UserForbiddenException("Only Managers can schedule shifts");
        }
        return CompletableFuture.supplyAsync(() -> shiftService.createShift(shiftRequest));

    }

    public CompletableFuture<String> fallbackMethod(ShiftRequest shiftRequest, RuntimeException runtimeException) {
        return CompletableFuture.supplyAsync(() -> "Oops, something went wrong. Try again later.");
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<ShiftResponse> getAllShifts() {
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
    public void deleteShift(@PathVariable Integer id) {
        shiftService.deleteShift(id);
    }
}
