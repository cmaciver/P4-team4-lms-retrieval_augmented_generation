package com.project3.lms.application.service;

import com.project3.lms.domain.Assessment;
import com.project3.lms.domain.AssessmentStatus;
import com.project3.lms.domain.Enrollment;
import com.project3.lms.domain.EnrollmentStatus;
import com.project3.lms.infrastructure.persistence.AssessmentRepository;
import com.project3.lms.infrastructure.persistence.AttemptRepository;
import com.project3.lms.infrastructure.persistence.EnrollmentRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * A learner finishes a course when every required lesson is complete (content-service tells us)
 * and every published assessment has a passing attempt. Same rule as P2.
 */
@Service
@Transactional
public class CourseCompletionService {

    private final EnrollmentRepository enrollments;
    private final AssessmentRepository assessments;
    private final AttemptRepository attempts;
    private final EnrollmentService enrollmentService;
    private final EntityManager entityManager;

    public CourseCompletionService(
            EnrollmentRepository enrollments,
            AssessmentRepository assessments,
            AttemptRepository attempts,
            EnrollmentService enrollmentService,
            EntityManager entityManager
    ) {
        this.enrollments = enrollments;
        this.assessments = assessments;
        this.attempts = attempts;
        this.enrollmentService = enrollmentService;
        this.entityManager = entityManager;
    }

    /** Safe to repeat: does nothing if the learner isn't enrolled. */
    public void lessonsCompleted(UUID userId, Long courseId) {
        enrollments.lockByUserIdAndCourseId(userId, courseId)
                .ifPresent(enrollment -> {
                    enrollment.setLessonsCompleted(true);
                    enrollment.setProgressPercent(100);
                    checkAndComplete(userId, courseId);
                });
    }

    /** Returns true if the course is complete after this check. */
    public boolean checkAndComplete(UUID userId, Long courseId) {
        Enrollment enrollment = enrollments
                .findByUserIdAndCourseId(userId, courseId)
                .orElse(null);

        if (enrollment == null) {
            return false;
        }
        entityManager.flush();
        entityManager.refresh(enrollment, LockModeType.PESSIMISTIC_WRITE);
        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            return true;
        }
        if (enrollment.getStatus() != EnrollmentStatus.CONFIRMED
                || !enrollment.isLessonsCompleted()
                || !passedEveryAssessment(userId, courseId)) {
            return false;
        }

        enrollmentService.completeEnrollment(enrollment.getEnrollmentId());
        return true;
    }

    private boolean passedEveryAssessment(UUID userId, Long courseId) {
        List<Long> published = assessments
                .findByCourseIdAndStatusOrderByModuleIdAscSequenceNoAsc(
                        courseId, AssessmentStatus.PUBLISHED)
                .stream().map(Assessment::getAssessmentId).toList();
        return published.isEmpty()
                || attempts.countPassed(userId, published) == published.size();
    }
}
