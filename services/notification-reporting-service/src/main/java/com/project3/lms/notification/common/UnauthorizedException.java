package com.project3.lms.notification.common;

/** No valid login. */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
