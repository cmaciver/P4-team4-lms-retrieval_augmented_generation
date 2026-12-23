package com.project3.lms.notification.common;

/** A Kafka message that can never be processed (bad JSON, missing fields). Not retried; goes to the DLT. */
public class InvalidEventException extends RuntimeException {
    public InvalidEventException(String message) {
        super(message);
    }

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
