package com.caregiver.aiservice.dto;

import org.springframework.http.HttpHeaders;

/**
 * The X-User-* headers the gateway set for this request. ai-service passes them on when it calls
 * other services, so their own checks (e.g. manager-only endpoints) still apply to the real user.
 * This is safe because the gateway removes any X-User-* header a client sends, and only the
 * gateway's port is published, so these values always come from the Keycloak token.
 */
public record UserHeaders(String id, String title, String email) {

    public void copyTo(HttpHeaders headers) {
        if (id != null) headers.set("X-User-Id", id);
        if (title != null) headers.set("X-User-Title", title);
        if (email != null) headers.set("X-User-Email", email);
    }
}
