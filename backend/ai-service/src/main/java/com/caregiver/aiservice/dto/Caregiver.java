package com.caregiver.aiservice.dto;

/** A user from user-service GET /api/user. Only the ones with title CAREGIVER are used. */
public record Caregiver(Integer id, String keycloakId, String email, String title) {
}
