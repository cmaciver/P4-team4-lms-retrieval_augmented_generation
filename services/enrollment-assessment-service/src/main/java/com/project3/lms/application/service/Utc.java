package com.project3.lms.application.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** The database holds UTC times without a zone; the API sends them with one. */
final class Utc {

    private Utc() {
    }

    static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    static Instant instant(LocalDateTime time) {
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
