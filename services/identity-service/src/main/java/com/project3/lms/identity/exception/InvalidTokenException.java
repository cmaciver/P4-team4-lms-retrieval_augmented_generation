package com.project3.lms.identity.exception;

public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException() {
        super("Please log in again.");
    }
}
