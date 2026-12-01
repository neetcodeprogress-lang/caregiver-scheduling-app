package com.caregiver.userservice.controller.advice;

import com.caregiver.userservice.exceptions.UserForbiddenException;
import com.caregiver.userservice.exceptions.UserNotFoundException;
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
    @ResponseStatus(HttpStatus.FORBIDDEN)
    String userForbiddenHandler(UserForbiddenException e) {return e.getLocalizedMessage();}


}
