package com.caregiver.scheduleservice.dto;

import com.caregiver.scheduleservice.model.Day;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AvailabilityResponse {

    private Integer id;
    private Integer userId;
    private Day day;
    private LocalTime start;
    private LocalTime end;

}
