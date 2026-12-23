package com.project3.lms.infrastructure.messaging.kafka.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.application.service.CourseCompletionService;
import com.project3.lms.infrastructure.messaging.kafka.event.CourseCompletedPayload;
import com.project3.lms.infrastructure.messaging.kafka.event.EventEnvelope;
import com.project3.lms.infrastructure.messaging.kafka.inbox.InboxService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * content-service reports every required lesson done. That completes the enrollment once the
 * assessments are passed too; EnrollmentCompleted then lets the learner write a review.
 */
@Component
public class CourseCompletedListener {

    private final ObjectMapper objectMapper;
    private final InboxService inboxService;
    private final CourseCompletionService completionService;

    public CourseCompletedListener(
            ObjectMapper objectMapper,
            InboxService inboxService,
            CourseCompletionService completionService
    ) {
        this.objectMapper = objectMapper;
        this.inboxService = inboxService;
        this.completionService = completionService;
    }

    @KafkaListener(
            topics = "progress.events",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void handleProgressEvent(String message)
            throws JsonProcessingException {

        JsonNode json = objectMapper.readTree(message);

        if (!"CourseCompleted".equals(json.path("eventType").asText())) {
            return;
        }

        EventEnvelope<CourseCompletedPayload> event =
                objectMapper.convertValue(json, new TypeReference<>() {});

        inboxService.processOnce(event.eventId(), () ->
                completionService.lessonsCompleted(
                        event.payload().learnerId(),
                        event.payload().courseId()
                )
        );
    }
}
