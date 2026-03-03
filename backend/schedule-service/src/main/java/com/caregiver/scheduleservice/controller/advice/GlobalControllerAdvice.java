package com.caregiver.scheduleservice.controller.advice;

import com.caregiver.scheduleservice.exceptions.ShiftNotFoundException;
import com.caregiver.scheduleservice.exceptions.ShiftOverlapException;
import com.caregiver.scheduleservice.exceptions.UserForbiddenException;
import com.caregiver.scheduleservice.exceptions.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalControllerAdvice {

    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT) // same as unprocessable_entity i think which is now deprecated
    String userNotFoundHandler(UserNotFoundException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(UserForbiddenException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT) // same as unprocessable_entity i think which is now deprecated
    String userNotFoundHandler(UserForbiddenException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(ShiftOverlapException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT) // same as unprocessable_entity i think which is now deprecated
    String userNotFoundHandler(ShiftOverlapException e) {return e.getLocalizedMessage();}

    @ExceptionHandler(ShiftNotFoundException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT) // same as unprocessable_entity i think which is now deprecated
    String userNotFoundHandler(ShiftNotFoundException e) {return e.getLocalizedMessage();}
}
