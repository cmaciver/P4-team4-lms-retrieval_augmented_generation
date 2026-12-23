package com.project3.lms.notification.common;

/** Caller may not touch this resource. */
public class ForbiddenActionException extends RuntimeException {
    public ForbiddenActionException(String message) {
        super(message);
    }
}
