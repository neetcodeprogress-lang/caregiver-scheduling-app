package com.caregiver.scheduleservice.controller.advice;

import com.caregiver.scheduleservice.exceptions.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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
}
