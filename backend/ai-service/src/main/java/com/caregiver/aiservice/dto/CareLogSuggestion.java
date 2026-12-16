package com.caregiver.aiservice.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * One suggestion from Claude. The descriptions become part of the JSON schema Claude must follow
 * (structured outputs), so they double as instructions for each field.
 */
public record CareLogSuggestion(
        @JsonPropertyDescription("Short title, e.g. \"Try a protein-rich breakfast\"")
        String title,
        @JsonPropertyDescription("One of MEDICATION, FOOD, HYDRATION, SLEEP, RESTROOM, OTHER")
        String category,
        @JsonPropertyDescription("One or two sentences on what to try and which logs it is based on")
        String reason) {
}
