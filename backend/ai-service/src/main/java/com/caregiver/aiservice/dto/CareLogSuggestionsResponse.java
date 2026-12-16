package com.caregiver.aiservice.dto;

import java.util.List;

/** What POST /api/ai/carelog-suggestions returns: the suggestions, and how many logs from how many days they're based on. */
public record CareLogSuggestionsResponse(List<CareLogSuggestion> suggestions, int logsUsed, int days) {
}
