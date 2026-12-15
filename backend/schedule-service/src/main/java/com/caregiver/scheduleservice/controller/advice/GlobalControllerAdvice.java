package com.caregiver.scheduleservice.controller.advice;

import com.caregiver.scheduleservice.exceptions.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalControllerAdvice {

    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String userNotFoundHandler(UserNotFoundException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(UserForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    String userForbiddenHandler(UserForbiddenException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(ShiftOverlapException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    String shiftOverlapHandler(ShiftOverlapException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(ShiftNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String shiftNotFoundHandler(ShiftNotFoundException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(AvailabilityNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String availabilityNotFoundHandler(AvailabilityNotFoundException e) {return e.getLocalizedMessage();}

    // ResponseStatusException (400/409 from ShiftService, 503 from the circuit breaker) keeps its own status.
    // Without this, Spring sends its default JSON error body with the reason removed, so the client never sees why.
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<String> responseStatusHandler(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(e.getReason() != null ? e.getReason() : "");
    }
}
