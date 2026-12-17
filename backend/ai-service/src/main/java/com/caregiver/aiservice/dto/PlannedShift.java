package com.caregiver.aiservice.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** One shift in Claude's plan (structured output). Checked against the rules before it's shown. */
public record PlannedShift(
        @JsonPropertyDescription("The caregiver's id number, as given in the availability list")
        int caregiverId,
        @JsonPropertyDescription("Date of the shift, yyyy-MM-dd")
        String date,
        @JsonPropertyDescription("Start time, 24-hour HH:mm")
        String start,
        @JsonPropertyDescription("End time, 24-hour HH:mm, after the start on the same day")
        String end,
        @JsonPropertyDescription("One short sentence on why this shift, without naming the caregiver")
        String reason) {
}
