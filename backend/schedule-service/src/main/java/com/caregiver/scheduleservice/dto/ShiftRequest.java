package com.caregiver.scheduleservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ShiftRequest {
    private Integer userId;
    private LocalDate date;
    private LocalTime start;
    private LocalTime end;
}
