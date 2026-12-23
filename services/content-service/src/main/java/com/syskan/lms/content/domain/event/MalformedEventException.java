package com.syskan.lms.content.domain.event;

/**
 * The message cannot be understood (bad JSON, missing required fields).
 * Retrying will not help, so it goes straight to the dead-letter topic.
 */
public class MalformedEventException extends RuntimeException {

    public MalformedEventException(String message, Throwable cause) {
        super(message, cause);
    }

    public MalformedEventException(String message) {
        super(message);
    }
}
