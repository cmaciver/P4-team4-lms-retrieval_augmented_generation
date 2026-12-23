package com.project3.lms.notification.application;

import com.project3.lms.notification.common.InvalidEventException;
import com.project3.lms.notification.domain.*;
import com.project3.lms.notification.infrastructure.persistence.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationEventProcessorTest {

    @Mock ProcessedEventRepository processed;
    @Mock NotificationService notifications;
    @Mock UserProjectionRepository users;
    @Mock CourseProjectionRepository courses;
    @Mock EnrolmentProjectionRepository enrolments;
    @Mock ReviewProjectionRepository reviews;
    @Mock AttemptProjectionRepository attempts;
    @InjectMocks NotificationEventProcessor processor;

    private static EventEnvelope event(String type, Map<String, Object> payload) {
        return new EventEnvelope("evt-1", type, payload);
    }

    private static CourseProjection course(String id, String title, String trainerId) {
        CourseProjection c = new CourseProjection();
        c.setCourseId(id);
        c.setTitle(title);
        c.setTrainerId(trainerId);
        c.setStatus("PUBLISHED");
        return c;
    }

    private static EnrolmentProjection enrolment(String id, String learner, String course, String status, int percent) {
        EnrolmentProjection e = new EnrolmentProjection();
        e.setEnrolmentId(id);
        e.setLearnerId(learner);
        e.setCourseId(course);
        e.setStatus(status);
        e.setCompletionPercent(percent);
        return e;
    }

    // ---------- generic behaviour ----------

    @Test
    void duplicateEventIsSkipped() {
        when(processed.existsById("evt-1")).thenReturn(true);

        assertThat(processor.process(event("CoursePublished", Map.of("courseId", "c1")))).isFalse();

        verifyNoInteractions(notifications, courses);
        verify(processed, never()).save(any());
    }

    @Test
    void unknownEventTypeIsIgnoredAndNotRecorded() {
        assertThat(processor.process(event("SomethingNew", Map.of()))).isFalse();

        verify(processed, never()).save(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void handledEventIsRecorded() {
        assertThat(processor.process(event("UserStatusChanged", Map.of("userId", "u1", "status", "inactive")))).isTrue();

        ArgumentCaptor<ProcessedEvent> captor = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processed).save(captor.capture());
        assertThat(captor.getValue().getEventId()).isEqualTo("evt-1");
        assertThat(captor.getValue().getProcessedAt()).isNotNull();
    }

    @Test
    void missingRequiredFieldIsInvalid() {
        assertThatThrownBy(() ->
                processor.process(event("EnrollmentConfirmed",
                        Map.of("enrollmentId", "en1"))))
                .isInstanceOf(InvalidEventException.class);

        verify(processed, never()).save(any());
    }

    // ---------- identity ----------

    @Test
    void userRegisteredStoresRolesNormalised() {
        processor.process(event("UserRegistered", Map.of("userId", "u1", "fullName", "Ann", "status", "active",
                "roles", List.of("ROLE_trainer"))));

        ArgumentCaptor<UserProjection> captor = ArgumentCaptor.forClass(UserProjection.class);
        verify(users).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo("u1");
        assertThat(captor.getValue().getFullName()).isEqualTo("Ann");
        assertThat(captor.getValue().getStatus()).isEqualTo("ACTIVE");
        assertThat(captor.getValue().getRoles()).containsExactly("TRAINER");
    }

    @Test
    void userRegisteredWithoutRolesDefaultsToLearner() {
        processor.process(event("UserRegistered", Map.of("userId", "u1")));

        ArgumentCaptor<UserProjection> captor = ArgumentCaptor.forClass(UserProjection.class);
        verify(users).save(captor.capture());
        assertThat(captor.getValue().getRoles()).containsExactly("LEARNER");
        assertThat(captor.getValue().getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void userRegisteredKeepsExistingRolesWhenNoneSent() {
        UserProjection existing = new UserProjection();
        existing.setUserId("u1");
        existing.setStatus("ACTIVE");
        existing.getRoles().add("ADMIN");
        when(users.findById("u1")).thenReturn(Optional.of(existing));

        processor.process(event("UserRegistered", Map.of("userId", "u1")));

        assertThat(existing.getRoles()).containsExactly("ADMIN");
    }

    @Test
    void rolesChangedReplacesRoles() {
        UserProjection existing = new UserProjection();
        existing.setUserId("u1");
        existing.setStatus("ACTIVE");
        existing.getRoles().add("LEARNER");
        when(users.findById("u1")).thenReturn(Optional.of(existing));

        processor.process(event("UserRolesChanged", Map.of("userId", "u1", "roles", List.of("admin", "trainer"))));

        assertThat(existing.getRoles()).containsExactlyInAnyOrder("ADMIN", "TRAINER");
        verify(users).save(existing);
    }

    @Test
    void statusChangedCreatesUnknownUser() {
        processor.process(event("UserStatusChanged", Map.of("userId", "u9", "status", "inactive")));

        ArgumentCaptor<UserProjection> captor = ArgumentCaptor.forClass(UserProjection.class);
        verify(users).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("INACTIVE");
    }

    // ---------- course ----------

    @Test
    void coursePublishedStoresCourseAndNotifiesAdmins() {
        processor.process(event("CoursePublished", Map.of("courseId", "c1", "title", "Java", "trainerId", "t1")));

        ArgumentCaptor<CourseProjection> captor = ArgumentCaptor.forClass(CourseProjection.class);
        verify(courses).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("PUBLISHED");
        assertThat(captor.getValue().getTitle()).isEqualTo("Java");
        assertThat(captor.getValue().getTrainerId()).isEqualTo("t1");
        verify(notifications).notifyAdmins(NotificationType.COURSE_PUBLISHED, "Course published",
                "\"Java\" was published.", "COURSE", "c1", "evt-1");
    }

    @Test
    void coursePublishedWithoutAnyTitleUsesNeutralWording() {
        processor.process(event("CoursePublished", Map.of("courseId", "c1")));

        verify(notifications).notifyAdmins(eq(NotificationType.COURSE_PUBLISHED), anyString(),
                eq("A course was published."), eq("COURSE"), eq("c1"), eq("evt-1"));
    }

    @Test
    void courseArchivedNotifiesConfirmedLearners() {
        when(courses.findById("c1")).thenReturn(Optional.of(course("c1", "Java", "t1")));
        when(enrolments.findByCourseIdAndStatus("c1", "CONFIRMED")).thenReturn(List.of(
                enrolment("en1", "l1", "c1", "CONFIRMED", 0), enrolment("en2", "l2", "c1", "CONFIRMED", 0)));

        processor.process(event("CourseArchived", Map.of("courseId", "c1")));

        verify(courses).save(argThat(c -> "ARCHIVED".equals(c.getStatus())));
        verify(notifications).notifyUser("l1", NotificationType.COURSE_ARCHIVED, "Course archived",
                "\"Java\" has been archived.", "COURSE", "c1", "evt-1");
        verify(notifications).notifyUser(eq("l2"), eq(NotificationType.COURSE_ARCHIVED), anyString(), anyString(), eq("COURSE"), eq("c1"), eq("evt-1"));
    }

    @Test
    void courseArchivedAcceptsTitleFromEvent() {
        processor.process(event("CourseArchived", Map.of("courseId", "c1", "title", "Old Course")));

        verify(courses).save(argThat(c -> "Old Course".equals(c.getTitle())));
    }

    // ---------- enrolment ----------

    @Test
    void enrolmentConfirmedNotifiesLearnerAndTrainerFromCourseCopy() {
        when(courses.findById("c1")).thenReturn(Optional.of(course("c1", "Java", "t1")));
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentConfirmed", Map.of(
                "enrollmentId", "en1", "learnerId", "l1", "courseId", "c1")));

        verify(enrolments).save(argThat(e ->
                "CONFIRMED".equals(e.getStatus()) && "l1".equals(e.getLearnerId())));

        verify(notifications).notifyUser("l1", NotificationType.ENROLLED, "Enrollment confirmed",
                "You are now enrolled in Java.", "COURSE", "c1", "evt-1");

        verify(notifications).notifyUser("t1", NotificationType.NEW_ENROLLMENT, "New enrollment",
                "A learner enrolled in Java.", "COURSE", "c1", "evt-1");
    }

    @Test
    void enrolmentConfirmedWithoutKnownTrainerOnlyNotifiesLearner() {
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentConfirmed", Map.of(
                "enrollmentId", "en1", "learnerId", "l1", "courseId", "c1",
                "courseTitle", "Spring")));

        verify(notifications).notifyUser("l1", NotificationType.ENROLLED, "Enrollment confirmed",
                "You are now enrolled in Spring.", "COURSE", "c1", "evt-1");

        verify(notifications, never()).notifyUser(any(),
                eq(NotificationType.NEW_ENROLLMENT), any(), any(), any(), any(), any());
    }

    @Test
    void enrolmentConfirmedUsesTrainerFromEventAndNeverNotifiesTheLearnerTwice() {
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentConfirmed", Map.of(
                "enrollmentId", "en1", "learnerId", "same", "courseId", "c1",
                "trainerId", "same")));

        verify(notifications, never()).notifyUser(any(),
                eq(NotificationType.NEW_ENROLLMENT), any(), any(), any(), any(), any());
    }

    @Test
    void enrolmentConfirmedKeepsExistingProgress() {
        EnrolmentProjection existing = enrolment("en1", "l1", "c1", "CONFIRMED", 40);
        when(enrolments.findById("en1")).thenReturn(Optional.of(existing));
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentConfirmed", Map.of(
                "enrollmentId", "en1", "learnerId", "l1", "courseId", "c1")));

        assertThat(existing.getCompletionPercent()).isEqualTo(40);
    }

    @Test
    void enrolmentRejectedNotifiesLearnerWithReason() {
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentCancelled", Map.of(
                "enrollmentId", "en1", "learnerId", "l1", "courseId", "c1",
                "courseTitle", "Java", "reason", "COURSE_NOT_PUBLISHED")));

        verify(enrolments).save(argThat(e -> "REJECTED".equals(e.getStatus())));

        verify(notifications).notifyUser("l1", NotificationType.ENROLLMENT_REJECTED,
                "Enrollment not completed",
                "Your enrollment in Java could not be completed (COURSE_NOT_PUBLISHED).",
                "COURSE", "c1", "evt-1");
    }

    @Test
    void enrolmentRejectedWithoutReason() {
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentCancelled", Map.of(
                "enrollmentId", "en1", "learnerId", "l1", "courseId", "c1")));

        verify(notifications).notifyUser(eq("l1"), eq(NotificationType.ENROLLMENT_REJECTED),
                anyString(), eq("Your enrollment in the course could not be completed."),
                eq("COURSE"), eq("c1"), eq("evt-1"));
    }

    @Test
    void enrolmentCompletedSetsFullProgressAndNotifies() {
        when(enrolments.save(any(EnrolmentProjection.class))).thenAnswer(i -> i.getArgument(0));

        processor.process(event("EnrollmentCompleted", Map.of(
                "enrollmentId", "en1", "learnerId", "l1", "courseId", "c1",
                "courseTitle", "Java")));

        verify(enrolments).save(argThat(e ->
                "COMPLETED".equals(e.getStatus()) && e.getCompletionPercent() == 100));

        verify(notifications).notifyUser("l1", NotificationType.COURSE_COMPLETED,
                "Course completed", "Congratulations, you completed Java.",
                "COURSE", "c1", "evt-1");
    }

    @Test
    void lessonCompletedUpdatesProgressAndClamps() {
        EnrolmentProjection e = enrolment("en1", "l1", "c1", "CONFIRMED", 10);
        when(enrolments.findByLearnerIdAndCourseIdAndStatus("l1", "c1", "CONFIRMED")).thenReturn(List.of(e));

        processor.process(event("LessonCompleted", Map.of("learnerId", "l1", "courseId", "c1", "completionPercent", 150)));

        assertThat(e.getCompletionPercent()).isEqualTo(100);
        verify(enrolments).save(e);
    }

    @Test
    void lessonCompletedWithoutPercentChangesNothing() {
        assertThat(processor.process(event("LessonCompleted", Map.of("learnerId", "l1", "courseId", "c1")))).isTrue();

        verify(enrolments, never()).save(any());
    }

    // ---------- assessment ----------

    @Test
    void assessmentPassedNotifiesLearnerAndStoresAttempt() {
        processor.process(event("AssessmentGraded", Map.of("attemptId", "a1", "learnerId", "l1", "courseId", "c1",
                "passed", true, "score", 90, "assessmentTitle", "Quiz 1")));

        verify(attempts).save(argThat(a -> a.isPassed() && "a1".equals(a.getAttemptId()) && "c1".equals(a.getCourseId())));
        verify(notifications).notifyUser("l1", NotificationType.ASSESSMENT_PASSED, "Assessment passed",
                "You passed \"Quiz 1\" with a score of 90.", "ATTEMPT", "a1", "evt-1");
    }

    @Test
    void assessmentFailedNotifiesLearner() {
        processor.process(event("AssessmentGraded", Map.of("attemptId", "a1", "learnerId", "l1", "passed", "false")));

        verify(attempts).save(argThat(a -> !a.isPassed()));
        verify(notifications).notifyUser("l1", NotificationType.ASSESSMENT_FAILED, "Assessment not passed",
                "You did not pass the assessment.", "ATTEMPT", "a1", "evt-1");
    }

    @Test
    void assessmentGradedWithoutPassedFlagIsInvalid() {
        assertThatThrownBy(() -> processor.process(event("AssessmentGraded", Map.of("attemptId", "a1", "learnerId", "l1"))))
                .isInstanceOf(InvalidEventException.class);
    }

    // ---------- reviews ----------

    @Test
    void reviewCreatedPendingNotifiesAdmins() {
        when(courses.findById("c1")).thenReturn(Optional.of(course("c1", "Java", "t1")));

        processor.process(event("ReviewCreated", Map.of("reviewId", "r1", "courseId", "c1", "learnerId", "l1", "rating", 5)));

        verify(reviews).save(argThat(r -> "PENDING".equals(r.getModerationStatus()) && r.getRating() == 5));
        verify(notifications).notifyAdmins(NotificationType.REVIEW_SUBMITTED, "Review awaiting moderation",
                "A new review for Java is waiting for moderation.", "REVIEW", "r1", "evt-1");
    }

    @Test
    void reviewCreatedAlreadyVisibleDoesNotNotifyAdmins() {
        processor.process(event("ReviewCreated", Map.of("reviewId", "r1", "courseId", "c1", "moderationStatus", "VISIBLE")));

        verify(reviews).save(argThat(r -> "APPROVED".equals(r.getModerationStatus()) && r.getRating() == 0));
        verify(notifications, never()).notifyAdmins(any(), any(), any(), any(), any(), any());
    }

    @Test
    void reviewApprovedNotifiesLearner() {
        ReviewProjection existing = new ReviewProjection();
        existing.setReviewId("r1");
        existing.setCourseId("c1");
        existing.setLearnerId("l1");
        existing.setRating(4);
        existing.setModerationStatus("PENDING");
        when(reviews.findById("r1")).thenReturn(Optional.of(existing));
        when(courses.findById("c1")).thenReturn(Optional.of(course("c1", "Java", "t1")));

        processor.process(event("ReviewModerated", Map.of("reviewId", "r1", "status", "approved")));

        assertThat(existing.getModerationStatus()).isEqualTo("APPROVED");
        verify(notifications).notifyUser("l1", NotificationType.REVIEW_APPROVED, "Review approved",
                "Your review of Java is now visible.", "REVIEW", "r1", "evt-1");
    }

    @Test
    void reviewHiddenCountsAsRejected() {
        processor.process(event("ReviewModerated", Map.of("reviewId", "r1", "status", "HIDDEN",
                "courseId", "c1", "learnerId", "l1", "rating", 2, "courseTitle", "Java")));

        verify(reviews).save(argThat(r -> "REJECTED".equals(r.getModerationStatus()) && r.getRating() == 2));
        verify(notifications).notifyUser("l1", NotificationType.REVIEW_REJECTED, "Review rejected",
                "Your review of Java was not approved.", "REVIEW", "r1", "evt-1");
    }

    @Test
    void reviewBackToPendingNotifiesNobody() {
        processor.process(event("ReviewModerated", Map.of("reviewId", "r1", "status", "PENDING",
                "courseId", "c1", "learnerId", "l1")));

        verify(notifications, never()).notifyUser(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void reviewModeratedWithoutKnownLearnerStillUpdatesTheReport() {
        processor.process(event("ReviewModerated", Map.of("reviewId", "r1", "status", "APPROVED", "courseId", "c1")));

        verify(reviews).save(argThat(r -> "APPROVED".equals(r.getModerationStatus())));
        verify(notifications, never()).notifyUser(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void reviewModeratedForUnknownReviewWithoutCourseIsInvalid() {
        assertThatThrownBy(() -> processor.process(event("ReviewModerated", Map.of("reviewId", "r1", "status", "APPROVED"))))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void unknownModerationStatusIsInvalid() {
        assertThatThrownBy(() -> processor.process(event("ReviewModerated", Map.of("reviewId", "r1", "courseId", "c1", "status", "MAYBE"))))
                .isInstanceOf(InvalidEventException.class);
    }
}
