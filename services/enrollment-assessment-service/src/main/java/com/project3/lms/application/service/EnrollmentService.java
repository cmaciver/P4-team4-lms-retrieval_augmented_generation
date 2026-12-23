


package com.project3.lms.application.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.project3.lms.application.dto.response.CourseLearner;
import com.project3.lms.application.dto.response.EnrollmentSummary;
import com.project3.lms.application.dto.response.PageResponse;
import com.project3.lms.domain.CourseRef;
import com.project3.lms.domain.UserRef;
import com.project3.lms.infrastructure.persistence.CourseRefRepository;
import com.project3.lms.infrastructure.persistence.UserRefRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project3.lms.domain.Enrollment;
import com.project3.lms.domain.EnrollmentStatus;
import com.project3.lms.infrastructure.messaging.kafka.event.EnrollmentEventPayload;
import com.project3.lms.infrastructure.messaging.kafka.event.ValidateCoursePayload;
import com.project3.lms.infrastructure.messaging.kafka.outbox.OutboxService;
import com.project3.lms.infrastructure.persistence.EnrollmentRepository;
import com.project3.lms.presentation.exception.ResourceNotFoundException;

@Service
@Transactional
public class EnrollmentService {

    private static final Logger audit = LoggerFactory.getLogger("AUDIT");

    private static final String ENROLLMENT_TOPIC = "enrollment.events";
    private static final String ENROLLMENT_COMMAND_TOPIC =
            "enrollment.commands";

    private static final String AGGREGATE_TYPE = "ENROLLMENT";

    private final EnrollmentRepository enrollmentRepository;
    private final CourseRefRepository courses;
    private final UserRefRepository users;
    private final CourseAccess access;
    private final OutboxService outboxService;

    public EnrollmentService(
            EnrollmentRepository enrollmentRepository,
            CourseRefRepository courses,
            UserRefRepository users,
            CourseAccess access,
            OutboxService outboxService
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.courses = courses;
        this.users = users;
        this.access = access;
        this.outboxService = outboxService;
    }

    // Create a pending enrollment and request course validation.
    public Enrollment enroll(UUID userId, Long courseId) {

        if (userId == null || courseId == null) {
            throw new IllegalArgumentException(
                    "User ID and course ID are required."
            );
        }

        if (courses.findById(courseId)
                .filter(course -> course.getTrainerId().equals(userId))
                .isPresent()) {
            throw new AccessDeniedException(
                    "You can't enroll in your own course."
            );
        }

        enrollmentRepository.findByUserIdAndCourseId(userId, courseId)
                .ifPresent(previous -> {
                    if (previous.getStatus() != EnrollmentStatus.REJECTED) {
                        throw new IllegalStateException(
                                "You are already enrolled in this course."
                        );
                    }
                    // Start again under a new id: other services ignore an id they saw cancelled
                    enrollmentRepository.delete(previous);
                    enrollmentRepository.flush();
                });

        String sagaId = UUID.randomUUID().toString();

        Enrollment enrollment = new Enrollment(userId, courseId);
        enrollment.setSagaId(sagaId);

        enrollment = enrollmentRepository.save(enrollment);

        ValidateCoursePayload payload = new ValidateCoursePayload(
                sagaId,
                enrollment.getEnrollmentId(),
                enrollment.getCourseId(),
                enrollment.getUserId()
        );

        String enrollmentId = enrollment.getEnrollmentId().toString();

        outboxService.saveEvent(
                AGGREGATE_TYPE,
                enrollmentId,
                "ValidateCourse",
                ENROLLMENT_COMMAND_TOPIC,
                enrollmentId,
                null,
                payload
        );

        return enrollment;
    }

    /** A learner's own enrollments, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<EnrollmentSummary> myEnrollments(
            UUID userId,
            EnrollmentStatus status,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(
                page, size, Sort.by(Sort.Direction.DESC, "enrollmentId"));
        Page<Enrollment> found = status == null
                ? enrollmentRepository.findByUserId(userId, pageable)
                : enrollmentRepository.findByUserIdAndStatus(userId, status, pageable);

        return PageResponse.of(found, enrollment -> new EnrollmentSummary(
                enrollment.getEnrollmentId(),
                enrollment.getCourseId(),
                courses.findById(enrollment.getCourseId())
                        .map(CourseRef::getTitle)
                        .orElse("Course " + enrollment.getCourseId()),
                enrollment.getStatus(),
                Utc.instant(enrollment.getEnrolledAt()),
                Utc.instant(enrollment.getCompletedAt()),
                enrollment.getProgressPercent()
        ));
    }

    /** Who is taking or has finished a course, for its trainer or an admin. */
    @Transactional(readOnly = true)
    public List<CourseLearner> courseLearners(Long courseId) {
        access.requireCanEdit(courseId);

        List<Enrollment> found = enrollmentRepository
                .findByCourseIdAndStatusInOrderByEnrollmentIdDesc(
                        courseId,
                        List.of(EnrollmentStatus.CONFIRMED, EnrollmentStatus.COMPLETED));
        Map<UUID, UserRef> names = users
                .findAllById(found.stream().map(Enrollment::getUserId).toList())
                .stream()
                .collect(Collectors.toMap(UserRef::getUserId, Function.identity()));

        return found.stream().map(enrollment -> {
            UserRef user = names.get(enrollment.getUserId());
            return new CourseLearner(
                    enrollment.getEnrollmentId(),
                    enrollment.getUserId(),
                    user == null ? "Learner" : user.getFullName(),
                    user == null ? "" : user.getEmail(),
                    enrollment.getStatus(),
                    Utc.instant(enrollment.getEnrolledAt()),
                    Utc.instant(enrollment.getCompletedAt()),
                    enrollment.getProgressPercent()
            );
        }).toList();
    }

    @Transactional(readOnly = true)
    public Enrollment getEnrollment(Long enrollmentId) {
        return enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Enrollment not found: " + enrollmentId
                ));
    }

    @Transactional(readOnly = true)
    public Enrollment getEnrollmentForUser(
            Long enrollmentId,
            UUID userId
    ) {
        return enrollmentRepository
                .findByEnrollmentIdAndUserId(enrollmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Enrollment not found: " + enrollmentId
                ));
    }

    // Complete an active enrollment.
    public Enrollment completeEnrollment(Long enrollmentId) {

        Enrollment enrollment = getEnrollment(enrollmentId);

        if (enrollment.getStatus() != EnrollmentStatus.CONFIRMED) {
            throw new IllegalStateException(
                    "Only confirmed enrollments can be completed."
            );
        }

        enrollment.setStatus(EnrollmentStatus.COMPLETED);
        enrollment.setCompletedAt(Utc.now());

        enrollment = enrollmentRepository.save(enrollment);

        publishEnrollmentEvent(
                enrollment,
                "EnrollmentCompleted",
                null
        );

        return enrollment;
    }

    // Process the course-catalog service's validation response.
    public Enrollment processCourseValidation(
            Long enrollmentId,
            Long courseId,
            String sagaId,
            String reason,
            String traceId
    ) {

        Enrollment enrollment = getEnrollment(enrollmentId);

        if (!enrollment.getCourseId().equals(courseId)) {
            throw new IllegalArgumentException(
                    "Course ID does not match the enrollment."
            );
        }

        if (sagaId == null || sagaId.isBlank()) {
            throw new IllegalArgumentException(
                    "Saga ID is required for course validation."
            );
        }

        if (enrollment.getSagaId() == null
                || !enrollment.getSagaId().equals(sagaId)) {
            throw new IllegalArgumentException(
                    "Saga ID does not match the enrollment."
            );
        }

        // Ignore stale results if the enrollment has already changed state.
        if (enrollment.getStatus() != EnrollmentStatus.PENDING) {
            return enrollment;
        }

        if (reason != null
                && !reason.equals("COURSE_NOT_FOUND")
                && !reason.equals("COURSE_NOT_PUBLISHED")) {
            throw new IllegalArgumentException(
                    "Unsupported course validation reason: " + reason
            );
        }

        EnrollmentStatus outcome = reason == null
                ? EnrollmentStatus.CONFIRMED
                : EnrollmentStatus.REJECTED;
        if (enrollmentRepository.moveStatus(enrollmentId, EnrollmentStatus.PENDING, outcome) == 0) {
            return enrollment;
        }
        enrollment.setStatus(outcome);

        if (reason == null) {
            audit.info("ENROLLMENT_CONFIRMED enrollmentId={} learnerId={} courseId={}",
                    enrollmentId, enrollment.getUserId(), courseId);
        } else {
            audit.info("ENROLLMENT_REJECTED enrollmentId={} learnerId={} courseId={} reason={}",
                    enrollmentId, enrollment.getUserId(), courseId, reason);
        }

        String eventType = reason == null
                ? "EnrollmentConfirmed"
                : "EnrollmentCancelled";

        publishEnrollmentEvent(enrollment, eventType, traceId);

        return enrollment;
    }

    public void rejectPendingOlderThan(int seconds) {
        for (Enrollment enrollment : enrollmentRepository.findPendingOlderThan(seconds)) {
            if (enrollmentRepository.moveStatus(enrollment.getEnrollmentId(), EnrollmentStatus.PENDING, EnrollmentStatus.REJECTED) == 0) {
                continue;
            }
            audit.info("ENROLLMENT_REJECTED enrollmentId={} learnerId={} courseId={} reason=TIMEOUT",
                    enrollment.getEnrollmentId(), enrollment.getUserId(), enrollment.getCourseId());
            publishEnrollmentEvent(enrollment, "EnrollmentCancelled", null);
        }
    }

    // Write enrollment lifecycle events to the transactional outbox.
    private void publishEnrollmentEvent(
            Enrollment enrollment,
            String eventType,
            String traceId
    ) {

        EnrollmentEventPayload payload = new EnrollmentEventPayload(
                enrollment.getEnrollmentId(),
                enrollment.getUserId(),
                enrollment.getCourseId()
        );

        String enrollmentId = enrollment.getEnrollmentId().toString();

        outboxService.saveEvent(
                AGGREGATE_TYPE,
                enrollmentId,
                eventType,
                ENROLLMENT_TOPIC,
                enrollmentId,
                traceId,
                payload
        );
    }
}

