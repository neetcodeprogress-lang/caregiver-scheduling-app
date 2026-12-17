package com.caregiver.aiservice.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/** Claude's whole answer for a week (structured output). Coverage gaps are worked out by our code, not by Claude. */
public record ShiftPlan(
        @JsonPropertyDescription("The proposed new shifts")
        List<PlannedShift> shifts) {
}
