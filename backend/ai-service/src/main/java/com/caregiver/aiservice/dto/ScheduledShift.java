package com.caregiver.aiservice.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/** A shift that already exists, from schedule-service GET /api/schedule/shift. */
public record ScheduledShift(Integer userId, String keycloakId, LocalDate date, LocalTime start, LocalTime end) {

    public boolean overlaps(LocalTime from, LocalTime to) {
        return from.isBefore(end) && start.isBefore(to);
    }
}
