package com.caregiver.carelogservice.controller;

import com.caregiver.carelogservice.dto.CareLogRequest;
import com.caregiver.carelogservice.dto.CareLogResponse;
import com.caregiver.carelogservice.service.CareLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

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
    public void createCareLog(@RequestBody CareLogRequest careLogRequest,
                              @RequestHeader("X-User-Id") String keycloakId,
                              @RequestHeader(value = "X-User-Email", required = false) String email) {
        careLogService.createCareLog(careLogRequest, keycloakId, email);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<CareLogResponse> getAllCareLogs() {
        return careLogService.getAllCareLogs();
    }
}
