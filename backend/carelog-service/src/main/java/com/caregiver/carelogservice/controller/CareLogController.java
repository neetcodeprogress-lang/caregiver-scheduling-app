package com.caregiver.carelogservice.controller;

import com.caregiver.carelogservice.dto.CareLogRequest;
import com.caregiver.carelogservice.dto.CareLogResponse;
import com.caregiver.carelogservice.service.CareLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/carelog")
@RequiredArgsConstructor
public class CareLogController {
    private final CareLogService careLogService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    // The author comes from the X-User-* headers, which only the gateway sets (from the Keycloak token),
    // so a client can't write a log under someone else's name. Email is optional in the token.
    // Only caregivers write logs: managers can read all of them but not add to them.
    public void createCareLog(@RequestBody CareLogRequest careLogRequest,
                              @RequestHeader("X-User-Id") String keycloakId,
                              @RequestHeader(value = "X-User-Email", required = false) String email,
                              @RequestHeader("X-User-Title") String title) {
        if (!"CAREGIVER".equalsIgnoreCase(title)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only caregivers can write care logs");
        }
        careLogService.createCareLog(careLogRequest, keycloakId, email);
    }

    // Every log, newest first. With ?days=N, only logs from the last N days (1 to 365).
    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<CareLogResponse> getAllCareLogs(@RequestParam(required = false) Integer days) {
        if (days == null) {
            return careLogService.getAllCareLogs();
        }
        if (days < 1 || days > 365) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "days must be between 1 and 365");
        }
        return careLogService.getCareLogsFromLastDays(days);
    }
}
