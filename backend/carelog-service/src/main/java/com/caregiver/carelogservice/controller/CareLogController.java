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
//uncomment because i made a config for it
//@CrossOrigin(origins = "http://localhost:3001")
public class CareLogController {
    private final CareLogService careLogService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void createCareLog(@RequestBody CareLogRequest careLogRequest) {
        careLogService.createCareLog(careLogRequest);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<CareLogResponse> getAllCareLogs() {
        return careLogService.getAllCareLogs();
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.OK)
    public void deleteAllCareLogs() {
        careLogService.deleteAllCareLogs();
    }
}
