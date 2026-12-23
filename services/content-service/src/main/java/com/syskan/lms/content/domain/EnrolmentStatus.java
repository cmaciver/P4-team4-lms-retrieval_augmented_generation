package com.syskan.lms.content.domain;

/** Status of our local copy of an enrollment (from enrollment.events, or PENDING from the optional saga step). */
public enum EnrolmentStatus {
    /** Saga asked us to set up progress; not confirmed yet. Only used with progress.commands. */
    PENDING,
    CONFIRMED,
    CANCELLED,
    COMPLETED
}
