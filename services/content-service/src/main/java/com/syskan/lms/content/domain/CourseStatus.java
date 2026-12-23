package com.syskan.lms.content.domain;

/** Status of our local copy of a course (from course.events). */
public enum CourseStatus {
    /** Created or edited but not published: only its trainer and admins can see or edit the content. */
    DRAFT,
    PUBLISHED,
    ARCHIVED
}
