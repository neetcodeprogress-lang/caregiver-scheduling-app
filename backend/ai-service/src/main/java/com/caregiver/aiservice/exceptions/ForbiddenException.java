package com.caregiver.aiservice.exceptions;

/** The user isn't allowed to do this, e.g. a caregiver asking for schedule suggestions. Answered with 403. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
