package com.caregiver.aiservice.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * What POST /api/ai/shift-suggestions returns.
 * <ul>
 *   <li>{@code gaps}: coverage hours still uncovered if every suggestion is created, worked out by our code
 *   (so it's always right, whatever Claude says)</li>
 *   <li>{@code skipped}: Claude's shifts that broke a rule (outside availability, overlapping, wrong week...)
 *   and were left out</li>
 *   <li>{@code message}: set when there was nothing to plan with</li>
 * </ul>
 */
public record ShiftSuggestionsResponse(LocalDate weekStart, List<ShiftSuggestion> shifts, List<CoverageGap> gaps,
                                       int skipped, String message) {
}
