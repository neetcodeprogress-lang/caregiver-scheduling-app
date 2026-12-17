package com.caregiver.aiservice.dto;

import java.time.LocalDate;

/** Body of POST /api/ai/shift-suggestions. Any day of the week works; it's moved back to that week's Monday. */
public record ShiftSuggestionsRequest(LocalDate weekStart) {
}
