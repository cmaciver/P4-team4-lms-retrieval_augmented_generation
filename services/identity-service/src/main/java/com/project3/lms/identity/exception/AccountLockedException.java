package com.project3.lms.identity.exception;

public class AccountLockedException extends RuntimeException {
    public AccountLockedException() {
        super("Too many failed logins. Try again in 15 minutes.");
    }
}
