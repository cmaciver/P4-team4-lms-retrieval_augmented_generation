package com.project3.lms.notification.application;

import com.project3.lms.notification.common.InvalidEventException;
import com.project3.lms.notification.domain.*;
import com.project3.lms.notification.infrastructure.persistence.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.project3.lms.notification.application.NotificationService.*;

/**
 * Turns LMS events into notifications and keeps the read model (used by the admin report) current.
 * Each event is handled once: its id is stored in processed_events in the same transaction as its effects.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationEventProcessor {

    private final ProcessedEventRepository processedEvents;
    private final NotificationService notifications;
    private final UserProjectionRepository users;
    private final CourseProjectionRepository courses;
    private final EnrolmentProjectionRepository enrolments;
    private final ReviewProjectionRepository reviews;
    private final AttemptProjectionRepository attempts;

    /** @return true when the event was handled now; false when it was a duplicate or a type this service ignores */
    @Transactional
    public boolean process(EventEnvelope event) {
        if (processedEvents.existsById(event.eventId())) {
            log.debug("Skipping duplicate event {}", event.eventId());
            return false;
        }
        switch (event.eventType()) {
            // Identity
            case "UserRegistered" -> onUserRegistered(event);
            case "UserStatusChanged" -> onUserStatusChanged(event);
            case "UserRolesChanged" -> onUserRolesChanged(event);

            // Courses
            case "CoursePublished" -> onCoursePublished(event);
            case "CourseArchived" -> onCourseArchived(event);

            // Enrollment
            case "EnrollmentConfirmed" -> onEnrolmentConfirmed(event);
            case "EnrollmentCompleted" -> onEnrolmentCompleted(event);
            case "EnrollmentCancelled" -> onEnrolmentRejected(event);

            // Reviews
            case "ReviewCreated" -> onReviewCreated(event);
            case "ReviewModerated" -> onReviewModerated(event);
            case "ReviewUpdated" -> onReviewUpdated(event);
            case "ReviewDeleted" -> onReviewDeleted(event);

            // Other
            case "LessonCompleted" -> onLessonCompleted(event);
            case "AssessmentGraded" -> onAssessmentGraded(event);

            default -> {
                log.debug("Ignoring event type {}", event.eventType());
                return false;
            }
        }
        processedEvents.save(new ProcessedEvent(event.eventId(), Instant.now()));
        return true;
    }

    // ---------- identity ----------

    private void onUserRegistered(EventEnvelope event) {
        UserProjection user = userOrNew(event.require("userId"));
        if (event.text("fullName") != null) {
            user.setFullName(event.text("fullName"));
        }
        if (event.text("status") != null) {
            user.setStatus(event.text("status").toUpperCase());
        }
        List<String> roles = event.textList("roles");
        if (!roles.isEmpty()) {
            user.setRoles(normaliseRoles(roles));
        } else if (user.getRoles().isEmpty()) {
            user.setRoles(new HashSet<>(Set.of("LEARNER")));   // registration default role (FR-001)
        }
        users.save(user);
    }

    private void onUserStatusChanged(EventEnvelope event) {
        UserProjection user = userOrNew(event.require("userId"));
        user.setStatus(event.require("status").toUpperCase());
        users.save(user);
    }

    private void onUserRolesChanged(EventEnvelope event) {
        UserProjection user = userOrNew(event.require("userId"));
        user.setRoles(normaliseRoles(event.textList("roles")));
        users.save(user);
    }

    // ---------- course ----------

    private void onCoursePublished(EventEnvelope event) {
        String courseId = event.require("courseId");
        CourseProjection course = courseOrNew(courseId);
        if (event.text("title") != null) {
            course.setTitle(event.text("title"));
        }
        if (event.text("trainerId") != null) {
            course.setTrainerId(event.text("trainerId"));
        }
        course.setStatus("PUBLISHED");
        courses.save(course);

        String name = course.getTitle() == null ? "A course" : "\"" + course.getTitle() + "\"";
        notifications.notifyAdmins(NotificationType.COURSE_PUBLISHED, "Course published",
                name + " was published.", REF_COURSE, courseId, event.eventId());
    }

    private void onCourseArchived(EventEnvelope event) {
        String courseId = event.require("courseId");
        CourseProjection course = courseOrNew(courseId);
        if (event.text("title") != null) {
            course.setTitle(event.text("title"));
        }
        course.setStatus("ARCHIVED");
        courses.save(course);

        String title = courseTitle(event, courseId);
        for (EnrolmentProjection enrolment : enrolments.findByCourseIdAndStatus(courseId, "CONFIRMED")) {
            notifications.notifyUser(enrolment.getLearnerId(), NotificationType.COURSE_ARCHIVED, "Course archived",
                    "\"" + title + "\" has been archived.", REF_COURSE, courseId, event.eventId());
        }
    }

    // ---------- enrolment ----------

    private void onEnrolmentConfirmed(EventEnvelope event) {
        EnrolmentProjection enrolment = saveEnrolment(event, "CONFIRMED", null);
        String courseId = enrolment.getCourseId();
        String title = courseTitle(event, courseId);

        notifications.notifyUser(enrolment.getLearnerId(), NotificationType.ENROLLED, "Enrollment confirmed",
                "You are now enrolled in " + title + ".", REF_COURSE, courseId, event.eventId());

        String trainerId = event.text("trainerId") != null ? event.text("trainerId")
                : courses.findById(courseId).map(CourseProjection::getTrainerId).orElse(null);
        if (trainerId != null && !trainerId.equals(enrolment.getLearnerId())) {
            notifications.notifyUser(trainerId, NotificationType.NEW_ENROLLMENT, "New enrollment",
                    "A learner enrolled in " + title + ".", REF_COURSE, courseId, event.eventId());
        }
    }

    private void onEnrolmentRejected(EventEnvelope event) {
        EnrolmentProjection enrolment = saveEnrolment(event, "REJECTED", null);
        String reason = event.text("reason");
        notifications.notifyUser(enrolment.getLearnerId(), NotificationType.ENROLLMENT_REJECTED, "Enrollment not completed",
                "Your enrollment in " + courseTitle(event, enrolment.getCourseId()) + " could not be completed"
                        + (reason == null ? "." : " (" + reason + ")."),
                REF_COURSE, enrolment.getCourseId(), event.eventId());
    }

    private void onEnrolmentCompleted(EventEnvelope event) {
        EnrolmentProjection enrolment = saveEnrolment(event, "COMPLETED", 100);
        notifications.notifyUser(enrolment.getLearnerId(), NotificationType.COURSE_COMPLETED, "Course completed",
                "Congratulations, you completed " + courseTitle(event, enrolment.getCourseId()) + ".",
                REF_COURSE, enrolment.getCourseId(), event.eventId());
    }

    private void onLessonCompleted(EventEnvelope event) {
        String learnerId = event.require("learnerId");
        String courseId = event.require("courseId");
        Integer percent = event.integer("completionPercent");
        if (percent == null) {
            return;   // older producers may not send it; nothing to update
        }
        int clamped = Math.max(0, Math.min(100, percent));
        for (EnrolmentProjection enrolment : enrolments.findByLearnerIdAndCourseIdAndStatus(learnerId, courseId, "CONFIRMED")) {
            enrolment.setCompletionPercent(clamped);
            enrolments.save(enrolment);
        }
    }

    // ---------- assessment ----------

    private void onAssessmentGraded(EventEnvelope event) {
        String attemptId = event.require("attemptId");
        String learnerId = event.require("learnerId");
        Boolean passed = event.bool("passed");
        if (passed == null) {
            throw new InvalidEventException("AssessmentGraded is missing 'passed'.");
        }

        AttemptProjection attempt = attempts.findById(attemptId).orElseGet(AttemptProjection::new);
        attempt.setAttemptId(attemptId);
        attempt.setLearnerId(learnerId);
        attempt.setCourseId(event.text("courseId"));
        attempt.setPassed(passed);
        attempts.save(attempt);

        String assessment = event.text("assessmentTitle") == null ? "the assessment" : "\"" + event.text("assessmentTitle") + "\"";
        String score = event.text("score") == null ? "" : " with a score of " + event.text("score");
        notifications.notifyUser(learnerId,
                passed ? NotificationType.ASSESSMENT_PASSED : NotificationType.ASSESSMENT_FAILED,
                passed ? "Assessment passed" : "Assessment not passed",
                (passed ? "You passed " : "You did not pass ") + assessment + score + ".",
                REF_ATTEMPT, attemptId, event.eventId());
    }

    // ---------- reviews ----------

    private void onReviewCreated(EventEnvelope event) {
        String reviewId = event.require("reviewId");
        String courseId = event.require("courseId");
        ReviewProjection review = reviews.findById(reviewId).orElseGet(ReviewProjection::new);
        review.setReviewId(reviewId);
        review.setCourseId(courseId);
        review.setLearnerId(event.text("learnerId"));
        review.setRating(event.integer("rating") == null ? 0 : event.integer("rating"));
        review.setModerationStatus(event.text("moderationStatus") == null ? "PENDING" : mapModeration(event.text("moderationStatus")));
        reviews.save(review);

        if ("PENDING".equals(review.getModerationStatus())) {
            notifications.notifyAdmins(NotificationType.REVIEW_SUBMITTED, "Review awaiting moderation",
                    "A new review for " + courseTitle(event, courseId) + " is waiting for moderation.",
                    REF_REVIEW, reviewId, event.eventId());
        }
    }
    private void onReviewUpdated(EventEnvelope event) {
        String reviewId = event.require("reviewId");

        ReviewProjection review = reviews.findById(reviewId)
                .orElseThrow(() -> new InvalidEventException(
                        "ReviewUpdated for unknown review " + reviewId));

        review.setRating(event.integer("rating") == null
                ? review.getRating()
                : event.integer("rating"));

        review.setModerationStatus("PENDING");

        reviews.save(review);

        notifications.notifyAdmins(
                NotificationType.REVIEW_SUBMITTED,
                "Review updated",
                "An updated review is waiting for moderation.",
                REF_REVIEW,
                reviewId,
                event.eventId()
        );
    }

    private void onReviewDeleted(EventEnvelope event) {
        String reviewId = event.require("reviewId");

        reviews.deleteById(reviewId);
    }

    private void onReviewModerated(EventEnvelope event) {
        String reviewId = event.require("reviewId");
        String status = mapModeration(event.require("status"));
        ReviewProjection review = reviews.findById(reviewId).orElseGet(ReviewProjection::new);
        review.setReviewId(reviewId);
        if (event.text("courseId") != null) {
            review.setCourseId(event.text("courseId"));
        }
        if (event.text("learnerId") != null) {
            review.setLearnerId(event.text("learnerId"));
        }
        if (event.integer("rating") != null) {
            review.setRating(event.integer("rating"));
        }
        if (review.getCourseId() == null) {
            throw new InvalidEventException("ReviewModerated for unknown review " + reviewId + " needs a 'courseId'.");
        }
        review.setModerationStatus(status);
        reviews.save(review);

        if (review.getLearnerId() != null && !"PENDING".equals(status)) {
            boolean approved = "APPROVED".equals(status);
            notifications.notifyUser(review.getLearnerId(),
                    approved ? NotificationType.REVIEW_APPROVED : NotificationType.REVIEW_REJECTED,
                    approved ? "Review approved" : "Review rejected",
                    approved ? "Your review of " + courseTitle(event, review.getCourseId()) + " is now visible."
                            : "Your review of " + courseTitle(event, review.getCourseId()) + " was not approved.",
                    REF_REVIEW, reviewId, event.eventId());
        }
    }

    // ---------- helpers ----------

    /** The monolith says APPROVED/REJECTED; the P3 review ERD says VISIBLE/HIDDEN. Both are accepted. */
    private static String mapModeration(String value) {
        return switch (value.toUpperCase()) {
            case "APPROVED", "VISIBLE" -> "APPROVED";
            case "REJECTED", "HIDDEN" -> "REJECTED";
            case "PENDING" -> "PENDING";
            default -> throw new InvalidEventException("Unknown moderation status '" + value + "'.");
        };
    }

    private EnrolmentProjection saveEnrolment(EventEnvelope event, String status, Integer percent) {
        // contracts/events/enrollment spells it enrollmentId; the older spelling still works
        String enrolmentId = event.text("enrollmentId") != null
                ? event.text("enrollmentId") : event.require("enrolmentId");
        EnrolmentProjection enrolment = enrolments.findById(enrolmentId).orElseGet(EnrolmentProjection::new);
        enrolment.setEnrolmentId(enrolmentId);
        enrolment.setLearnerId(event.require("learnerId"));
        enrolment.setCourseId(event.require("courseId"));
        enrolment.setStatus(status);
        if (percent != null) {
            enrolment.setCompletionPercent(percent);
        }
        return enrolments.save(enrolment);
    }

    /** Title from the event if it carries one, else from the local course copy, else a neutral phrase. */
    private String courseTitle(EventEnvelope event, String courseId) {
        if (event.text("courseTitle") != null) {
            return event.text("courseTitle");
        }
        Optional<CourseProjection> known = courses.findById(courseId);
        if (known.isPresent() && known.get().getTitle() != null) {
            return known.get().getTitle();
        }
        return "the course";
    }

    private UserProjection userOrNew(String userId) {
        return users.findById(userId).orElseGet(() -> {
            UserProjection user = new UserProjection();
            user.setUserId(userId);
            user.setStatus("ACTIVE");
            return user;
        });
    }

    private CourseProjection courseOrNew(String courseId) {
        return courses.findById(courseId).orElseGet(() -> {
            CourseProjection course = new CourseProjection();
            course.setCourseId(courseId);
            return course;
        });
    }

    private static Set<String> normaliseRoles(List<String> roles) {
        return roles.stream()
                .map(r -> r.toUpperCase().replaceFirst("^ROLE_", ""))
                .collect(Collectors.toCollection(HashSet::new));
    }
}
