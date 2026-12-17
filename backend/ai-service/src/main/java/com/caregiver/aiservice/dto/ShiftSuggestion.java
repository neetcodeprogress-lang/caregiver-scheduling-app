package com.caregiver.aiservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A checked shift suggestion, with everything the page needs to create it through the existing
 * POST /api/schedule/shift (userId, keycloakId, date, start, end).
 */
public record ShiftSuggestion(
        Integer userId,
        String keycloakId,
        String email,
        LocalDate date,
        @JsonFormat(pattern = "HH:mm") LocalTime start,
        @JsonFormat(pattern = "HH:mm") LocalTime end,
        String reason) {
}
