package com.caregiver.scheduleservice.exceptions;

public class ShiftOverlapException extends RuntimeException {
    public ShiftOverlapException(String message) {
        super(message);
    }
}
