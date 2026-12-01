package com.caregiver.userservice.exceptions;

public class UserForbiddenException extends RuntimeException {
    public UserForbiddenException(String msg) {
        super(msg);
    }
}
