
package com.project3.lms.infrastructure.messaging.kafka.listener;

import java.util.Set;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.application.service.EnrollmentService;
import com.project3.lms.infrastructure.messaging.kafka.event.CourseValidatedPayload;
import com.project3.lms.infrastructure.messaging.kafka.event.EventEnvelope;
import com.project3.lms.infrastructure.messaging.kafka.inbox.InboxService;

@Component
public class CourseValidatedListener {

    // The catalog answers with one of these; CourseRejected carries the reason
    private static final Set<String> EVENT_TYPES =
            Set.of("CourseValidated", "CourseRejected");
    private static final int SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final InboxService inboxService;
    private final EnrollmentService enrollmentService;

    public CourseValidatedListener(
            ObjectMapper objectMapper,
            InboxService inboxService,
            EnrollmentService enrollmentService
    ) {
        this.objectMapper = objectMapper;
        this.inboxService = inboxService;
        this.enrollmentService = enrollmentService;
    }

    @KafkaListener(
            topics = "enrollment.events",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void handleCourseValidated(String message) {

        try {
            EventEnvelope<CourseValidatedPayload> event =
                    objectMapper.readValue(
                            message,
                            new TypeReference<EventEnvelope<CourseValidatedPayload>>() {}
                    );

            // Ignore events belonging to other listeners.
            if (event == null || event.eventType() == null
                    || !EVENT_TYPES.contains(event.eventType())) {
                return;
            }

            if (event.schemaVersion() != SCHEMA_VERSION) {
                throw new IllegalArgumentException(
                        "Unsupported CourseValidated schema version: "
                                + event.schemaVersion()
                );
            }

            validateEvent(event);

            CourseValidatedPayload payload = event.payload();

            // Process each event only once.
            inboxService.processOnce(event.eventId(), () ->
                    enrollmentService.processCourseValidation(
                            payload.enrollmentId(),
                            payload.courseId(),
                            payload.sagaId(),
                            payload.reason(),
                            event.traceId()
                    )
            );

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to process CourseValidated event.",
                    exception
            );
        }
    }

    private void validateEvent(
            EventEnvelope<CourseValidatedPayload> event
    ) {
        if (event.eventId() == null || event.eventId().isBlank()) {
            throw new IllegalArgumentException(
                    "Event ID is required."
            );
        }

        if (event.payload() == null) {
            throw new IllegalArgumentException(
                    "CourseValidated payload is required."
            );
        }

        CourseValidatedPayload payload = event.payload();

        if (payload.sagaId() == null || payload.sagaId().isBlank()) {
            throw new IllegalArgumentException(
                    "Saga ID is required."
            );
        }

        if (payload.enrollmentId() == null || payload.courseId() == null) {
            throw new IllegalArgumentException(
                    "Enrollment ID and course ID are required."
            );
        }

        if ("CourseRejected".equals(event.eventType())
                && payload.reason() == null) {
            throw new IllegalArgumentException(
                    "CourseRejected needs a reason."
            );
        }

        if (payload.reason() != null
                && !payload.reason().equals("COURSE_NOT_FOUND")
                && !payload.reason().equals("COURSE_NOT_PUBLISHED")) {

            throw new IllegalArgumentException(
                    "Invalid course validation reason: " + payload.reason()
            );
        }
    }
}
