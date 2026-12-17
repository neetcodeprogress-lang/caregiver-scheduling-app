package com.caregiver.aiservice.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** One caregiver's hours for one day of the week, from schedule-service GET /api/schedule/availability. */
public record AvailabilitySlot(String keycloakId, DayOfWeek day, LocalTime start, LocalTime end) {

    public boolean contains(LocalTime from, LocalTime to) {
        return !from.isBefore(start) && !to.isAfter(end);
    }
}
