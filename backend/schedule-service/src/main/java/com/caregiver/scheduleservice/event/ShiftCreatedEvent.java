package com.caregiver.scheduleservice.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

// Sent to notification-service, which emails the caregiver about their new shift
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ShiftCreatedEvent {
    private Integer shiftId;
    private String email;
    private LocalDate date;
    private LocalTime start;
    private LocalTime end;
}
