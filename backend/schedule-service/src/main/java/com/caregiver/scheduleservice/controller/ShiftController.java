package com.caregiver.scheduleservice.controller;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.service.ShiftService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/schedule/shift")
@RequiredArgsConstructor
public class ShiftController {

    private final ShiftService shiftService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void createShift(@RequestBody ShiftRequest shiftRequest) {
        shiftService.createShift(shiftRequest);
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<ShiftResponse> getAllShifts() {
        return shiftService.getAllShifts();
    }
}
