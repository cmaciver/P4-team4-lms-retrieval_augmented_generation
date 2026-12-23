package com.syskan.lms.content.application;

import com.syskan.lms.content.common.ApiException;
import com.syskan.lms.content.domain.CourseRef;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.infrastructure.persistence.CourseRefRepository;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import com.syskan.lms.content.security.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * Who may see or change a course's content. Uses our local copies of courses and enrollments
 * (kept up to date from Kafka), so no call to another service is needed. In P2 this was
 * CourseService.canManage and EnrollmentService.isEnrolled.
 */
@Component
public class CourseAccess {

    private final CourseRefRepository courses;
    private final EnrolmentRefRepository enrolments;

    public CourseAccess(CourseRefRepository courses, EnrolmentRefRepository enrolments) {
        this.courses = courses;
        this.enrolments = enrolments;
    }

    /** A course the user may look at. Drafts are hidden (404) from everyone but their trainer and admins. */
    public CourseRef visible(Long courseId, CurrentUser user) {
        CourseRef course = find(courseId);
        if (course.getStatus() == CourseStatus.DRAFT && !canManage(course, user)) {
            throw notFound(courseId);
        }
        return course;
    }

    /** A course the user may change: its trainer or an admin. */
    public CourseRef managed(Long courseId, CurrentUser user) {
        CourseRef course = find(courseId);
        if (!canManage(course, user)) {
            throw ApiException.forbidden("NOT_COURSE_OWNER", "Only this course's trainer or an admin can change it.");
        }
        return course;
    }

    public boolean canManage(CourseRef course, CurrentUser user) {
        return user.isAdmin() || course.getTrainerId().equals(user.id());
    }

    /** Confirmed or completed enrollments open the content; pending or cancelled ones do not. */
    public boolean isEnrolled(CurrentUser user, Long courseId) {
        if (!user.loggedIn()) {
            return false;
        }
        return enrolments.findById(EnrolmentRefId.of(courseId, user.id()))
                .map(e -> e.getStatus() == EnrolmentStatus.CONFIRMED || e.getStatus() == EnrolmentStatus.COMPLETED)
                .orElse(false);
    }

    public boolean hasCompleted(CurrentUser user, Long courseId) {
        return enrolments.findById(EnrolmentRefId.of(courseId, user.id()))
                .map(e -> e.getStatus() == EnrolmentStatus.COMPLETED)
                .orElse(false);
    }

    private CourseRef find(Long courseId) {
        return courses.findById(courseId).orElseThrow(() -> notFound(courseId));
    }

    private static ApiException notFound(Long courseId) {
        return ApiException.notFound("COURSE_NOT_FOUND", "There is no course " + courseId + ".");
    }
}
