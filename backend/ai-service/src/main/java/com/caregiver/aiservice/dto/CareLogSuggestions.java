package com.caregiver.aiservice.dto;

import java.util.List;

/** The shape Claude has to answer in (structured outputs turn this class into a JSON schema). */
public record CareLogSuggestions(List<CareLogSuggestion> suggestions) {
}
