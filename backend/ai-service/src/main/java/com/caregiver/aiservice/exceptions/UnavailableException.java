package com.caregiver.aiservice.exceptions;

/**
 * Something ai-service depends on (carelog-service or the Claude API) didn't answer, or answered
 * with an error. Becomes a 503 with this message (see GlobalControllerAdvice); the cause is only logged.
 */
public class UnavailableException extends RuntimeException {
    public UnavailableException(String message) {
        super(message);
    }

    public UnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
