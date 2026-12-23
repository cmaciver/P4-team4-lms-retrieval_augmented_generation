package com.project3.lms.notification.common;

/** Notification (or other resource) does not exist. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
