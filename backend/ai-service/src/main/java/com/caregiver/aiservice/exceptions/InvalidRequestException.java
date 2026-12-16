package com.caregiver.aiservice.exceptions;

/** A request we won't send to Claude, e.g. an empty or too long question. Answered with 400. */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
