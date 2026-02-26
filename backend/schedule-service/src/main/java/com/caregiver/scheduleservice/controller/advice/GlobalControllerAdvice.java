package com.caregiver.scheduleservice.controller.advice;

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


}
