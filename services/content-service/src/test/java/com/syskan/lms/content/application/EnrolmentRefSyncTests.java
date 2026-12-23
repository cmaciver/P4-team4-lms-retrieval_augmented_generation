package com.syskan.lms.content.application;

import static com.syskan.lms.content.TestEvents.envelope;
import static org.assertj.core.api.Assertions.assertThat;

import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.domain.EnrolmentRef;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** enrollment.events handling, called directly (no Kafka). */
class EnrolmentRefSyncTests extends IntegrationTest {

    @Autowired EnrolmentRefSync sync;
    @Autowired EnrolmentRefRepository enrolments;

    private final Long courseId = TestEvents.id();
    private final UUID learnerId = UUID.randomUUID();
    private final EnrolmentRefId id = EnrolmentRefId.of(courseId, learnerId);

    @Test
    void confirmedCreatesEnrolment() {
        sync.handle(event("EnrollmentConfirmed"));

        assertThat(status()).isEqualTo(EnrolmentStatus.CONFIRMED);
    }

    @Test
    void cancelledAndCompletedUpdateTheStatus() {
        sync.handle(event("EnrollmentConfirmed"));

        sync.handle(event("EnrollmentCancelled"));
        assertThat(status()).isEqualTo(EnrolmentStatus.CANCELLED);

        sync.handle(event("EnrollmentCompleted"));
        assertThat(status()).isEqualTo(EnrolmentStatus.COMPLETED);
    }

    @Test
    void rejectedRemovesPendingEnrolment() {
        enrolments.save(EnrolmentRef.create(id, EnrolmentStatus.PENDING, Instant.now()));

        sync.handle(event("EnrollmentRejected"));

        assertThat(enrolments.findById(id)).isEmpty();
    }

    @Test
    void rejectedLeavesConfirmedEnrolmentAlone() {
        sync.handle(event("EnrollmentConfirmed"));

        sync.handle(event("EnrollmentRejected"));

        assertThat(status()).isEqualTo(EnrolmentStatus.CONFIRMED);
    }

    @Test
    void rejectedForUnknownEnrolmentDoesNothing() {
        sync.handle(event("EnrollmentRejected"));

        assertThat(enrolments.findById(id)).isEmpty();
    }

    @Test
    void duplicateAndUnknownEventsChangeNothing() {
        UUID eventId = UUID.randomUUID();
        sync.handle(envelope(eventId, "EnrollmentConfirmed", payload()));

        sync.handle(envelope(eventId, "EnrollmentCancelled", payload()));   // duplicate id
        sync.handle(event("EnrollmentRequested"));                           // not for us

        assertThat(status()).isEqualTo(EnrolmentStatus.CONFIRMED);
    }

    private com.syskan.lms.content.domain.event.EventEnvelope event(String type) {
        return envelope(type, payload());
    }

    private Map<String, Object> payload() {
        return Map.of("enrollmentId", TestEvents.id(), "learnerId", learnerId, "courseId", courseId);
    }

    private EnrolmentStatus status() {
        return enrolments.findById(id).orElseThrow().getStatus();
    }
}
