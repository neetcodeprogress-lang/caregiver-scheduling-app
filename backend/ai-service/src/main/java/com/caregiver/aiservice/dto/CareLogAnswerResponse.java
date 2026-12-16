package com.caregiver.aiservice.dto;

/**
 * What POST /api/ai/carelog-question returns: Claude's answer, and how many logs from how many days it's based on.
 * With no logs in that window the answer is null and Claude isn't asked.
 */
public record CareLogAnswerResponse(String answer, int logsUsed, int days) {
}
