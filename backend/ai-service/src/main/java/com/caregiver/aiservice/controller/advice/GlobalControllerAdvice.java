package com.caregiver.aiservice.controller.advice;

import com.caregiver.aiservice.exceptions.ForbiddenException;
import com.caregiver.aiservice.exceptions.InvalidRequestException;
import com.caregiver.aiservice.exceptions.UnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Slf4j
public class GlobalControllerAdvice {

    // The body is a short plain-text message the page can show as is; the details stay in the log
    @ExceptionHandler(UnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    String unavailableHandler(UnavailableException e) {
        log.warn("{}", e.getMessage(), e.getCause());
        return e.getMessage();
    }

    @ExceptionHandler(InvalidRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String invalidRequestHandler(InvalidRequestException e) {
        return e.getMessage();
    }

    @ExceptionHandler(ForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    String forbiddenHandler(ForbiddenException e) {
        return e.getMessage();
    }
}
