package com.syskan.lms.content.domain;

/** VIDEO, DOCUMENT and LINK lessons point at a resource URL; TEXT lessons carry their own text. */
public enum LessonType {
    VIDEO,
    DOCUMENT,
    LINK,
    TEXT;

    public boolean needsUrl() {
        return this != TEXT;
    }
}
