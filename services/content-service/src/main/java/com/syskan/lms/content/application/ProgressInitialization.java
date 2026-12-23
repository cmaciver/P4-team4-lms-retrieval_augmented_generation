package com.syskan.lms.content.application;

import com.syskan.lms.content.domain.CourseRef;
import com.syskan.lms.content.domain.EnrolmentRef;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.domain.event.EventTypes;
import com.syskan.lms.content.domain.event.InitializeProgress;
import com.syskan.lms.content.domain.event.ProgressInitializationFailed;
import com.syskan.lms.content.domain.event.ProgressInitializationFailed.Reason;
import com.syskan.lms.content.domain.event.ProgressInitialized;
import com.syskan.lms.content.domain.event.Topics;
import com.syskan.lms.content.infrastructure.messaging.EventJson;
import com.syskan.lms.content.infrastructure.messaging.OutboxWriter;
import com.syskan.lms.content.infrastructure.messaging.ProcessedEvents;
import com.syskan.lms.content.infrastructure.persistence.CourseRefRepository;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Optional saga step proposed by M4 (contracts/events/enrollment/InitializeProgress.v1.schema.json).
 * Handles InitializeProgress from the enrollment saga and replies on enrollment.events
 * (ProgressInitialized or ProgressInitializationFailed), like course-catalog's saga replies.
 * The reply goes through the outbox, in the same transaction as the enrolment_ref change.
 */
@Service
public class ProgressInitialization {

    private static final Logger log = LoggerFactory.getLogger(ProgressInitialization.class);
    private static final String AGGREGATE = "Enrollment";

    private final CourseRefRepository courses;
    private final EnrolmentRefRepository enrolments;
    private final ProcessedEvents processed;
    private final OutboxWriter outbox;
    private final EventJson json;
    private final Clock clock;

    public ProgressInitialization(CourseRefRepository courses, EnrolmentRefRepository enrolments,
            ProcessedEvents processed, OutboxWriter outbox, EventJson json, Clock clock) {
        this.courses = courses;
        this.enrolments = enrolments;
        this.processed = processed;
        this.outbox = outbox;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (!processed.markIfFirst(event.eventId())) {
            log.debug("Skipping duplicate {} {}", event.eventType(), event.eventId());
            return;
        }
        if (!EventTypes.INITIALIZE_PROGRESS.equals(event.eventType())) {
            log.debug("Ignoring {} on progress.commands", event.eventType());
            return;
        }
        InitializeProgress command = json.payload(event, InitializeProgress.class);

        Optional<CourseRef> course = courses.findById(command.courseId());
        if (course.isEmpty()) {
            fail(command, Reason.COURSE_NOT_FOUND);
            return;
        }
        if (!course.get().isPublished()) {
            fail(command, Reason.COURSE_NOT_PUBLISHED);
            return;
        }

        EnrolmentRefId id = EnrolmentRefId.of(command.courseId(), command.learnerId());
        if (enrolments.findById(id).isEmpty()) {
            enrolments.save(EnrolmentRef.create(id, EnrolmentStatus.PENDING, clock.instant()));
        }
        outbox.append(Topics.SAGA_REPLIES, command.enrollmentId(), AGGREGATE, command.enrollmentId(),
                EventTypes.PROGRESS_INITIALIZED, ProgressInitialized.from(command));
    }

    private void fail(InitializeProgress command, Reason reason) {
        log.info("Cannot initialize progress for enrollment {}: {}", command.enrollmentId(), reason);
        outbox.append(Topics.SAGA_REPLIES, command.enrollmentId(), AGGREGATE, command.enrollmentId(),
                EventTypes.PROGRESS_INITIALIZATION_FAILED, ProgressInitializationFailed.from(command, reason));
    }
}
