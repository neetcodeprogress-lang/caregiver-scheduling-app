package com.caregiver.aiservice.dto;

import java.time.Instant;

/**
 * One care log as ai-service reads it from carelog-service. Only the fields Claude needs:
 * the author's id and email in carelog-service's response are left out on purpose, so they
 * can never end up in a prompt.
 */
public record CareLogEntry(String category, String description, Instant createdAt) {
}
