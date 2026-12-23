package com.project3.lms.application.service;

import com.project3.lms.domain.CourseRef;
import com.project3.lms.domain.EnrollmentStatus;
import com.project3.lms.infrastructure.persistence.CourseRefRepository;
import com.project3.lms.infrastructure.persistence.EnrollmentRepository;
import com.project3.lms.presentation.exception.ResourceNotFoundException;
import com.project3.lms.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Who may see or change a course's assessments and learners. */
@Component
public class CourseAccess {

    private final CourseRefRepository courses;
    private final EnrollmentRepository enrollments;
    private final CurrentUser currentUser;

    public CourseAccess(
            CourseRefRepository courses,
            EnrollmentRepository enrollments,
            CurrentUser currentUser
    ) {
        this.courses = courses;
        this.enrollments = enrollments;
        this.currentUser = currentUser;
    }

    public CourseRef find(Long courseId) {
        return courses.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Course " + courseId + " not found."
                ));
    }

    /** The course's trainer or an admin. */
    public boolean canEdit(CourseRef course) {
        return currentUser.isAdmin()
                || course.getTrainerId().equals(currentUser.id());
    }

    public CourseRef requireCanEdit(Long courseId) {
        CourseRef course = find(courseId);
        if (!canEdit(course)) {
            throw new AccessDeniedException(
                    "Only this course's trainer or an admin can do that."
            );
        }
        return course;
    }

    /** Returns the caller's id. */
    public UUID requireEnrolled(Long courseId) {
        UUID me = currentUser.id();
        boolean enrolled = enrollments.findByUserIdAndCourseId(me, courseId)
                .map(enrollment -> enrollment.getStatus())
                .filter(status -> status == EnrollmentStatus.CONFIRMED
                        || status == EnrollmentStatus.COMPLETED)
                .isPresent();
        if (!enrolled) {
            throw new AccessDeniedException(
                    "Enroll in this course to open its assessments."
            );
        }
        return me;
    }
}
