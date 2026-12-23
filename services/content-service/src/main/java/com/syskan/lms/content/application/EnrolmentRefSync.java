package com.syskan.lms.content.application;

import com.syskan.lms.content.domain.EnrolmentRef;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.domain.event.EnrollmentChanged;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.domain.event.EventTypes;
import com.syskan.lms.content.infrastructure.messaging.EventJson;
import com.syskan.lms.content.infrastructure.messaging.ProcessedEvents;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies enrollment.events to our local enrollment copy (enrolment_ref).
 * An EnrollmentConfirmed event is all content-service needs to let a learner into a course; the
 * optional saga step (ProgressInitialization) is not required for that.
 */
@Service
public class EnrolmentRefSync {

    private static final Logger log = LoggerFactory.getLogger(EnrolmentRefSync.class);

    private final EnrolmentRefRepository enrolments;
    private final ProcessedEvents processed;
    private final EventJson json;
    private final Clock clock;

    public EnrolmentRefSync(EnrolmentRefRepository enrolments, ProcessedEvents processed, EventJson json,
            Clock clock) {
        this.enrolments = enrolments;
        this.processed = processed;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (!processed.markIfFirst(event.eventId())) {
            log.debug("Skipping duplicate {} {}", event.eventType(), event.eventId());
            return;
        }
        switch (event.eventType()) {
            case EventTypes.ENROLLMENT_CONFIRMED -> upsert(payload(event), EnrolmentStatus.CONFIRMED);
            case EventTypes.ENROLLMENT_CANCELLED -> upsert(payload(event), EnrolmentStatus.CANCELLED);
            case EventTypes.ENROLLMENT_COMPLETED -> upsert(payload(event), EnrolmentStatus.COMPLETED);
            case EventTypes.ENROLLMENT_REJECTED -> removePending(payload(event));
            default -> log.debug("Ignoring {} on enrollment.events", event.eventType());
        }
    }

    private EnrollmentChanged payload(EventEnvelope event) {
        return json.payload(event, EnrollmentChanged.class);
    }

    private void upsert(EnrollmentChanged payload, EnrolmentStatus status) {
        EnrolmentRefId id = EnrolmentRefId.of(payload.courseId(), payload.learnerId());
        enrolments.findById(id).ifPresentOrElse(
                enrolment -> enrolment.changeStatus(status, clock.instant()),
                () -> enrolments.save(EnrolmentRef.create(id, status, clock.instant())));
    }

    /** Undo for the optional saga step: drop the PENDING row InitializeProgress created. */
    private void removePending(EnrollmentChanged payload) {
        enrolments.findById(EnrolmentRefId.of(payload.courseId(), payload.learnerId()))
                .filter(EnrolmentRef::isPending)
                .ifPresent(enrolments::delete);
    }
}
