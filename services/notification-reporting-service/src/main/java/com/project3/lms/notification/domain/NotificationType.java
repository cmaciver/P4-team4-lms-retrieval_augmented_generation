package com.project3.lms.notification.domain;

/** What a notification is about. Stored as text in notifications.type. */
public enum NotificationType {
    ENROLLED,           // learner: you enrolled in a course
    NEW_ENROLLMENT,     // trainer: a learner enrolled in your course
    ASSESSMENT_PASSED,
    ASSESSMENT_FAILED,
    COURSE_COMPLETED,
    REVIEW_SUBMITTED,   // admins: a review is waiting for moderation
    REVIEW_APPROVED,
    REVIEW_REJECTED,
    COURSE_PUBLISHED,   // admins: a trainer published a course
    ANNOUNCEMENT,
    // added in P3 (the enrolment saga can reject, and archives are announced to enrolled learners)
    ENROLLMENT_REJECTED,
    COURSE_ARCHIVED
}
