package com.project3.lms.review.infrastructure.messaging;

import java.util.Set;
import java.util.function.Consumer;
import java.util.UUID;

import com.project3.lms.review.common.Trace;
import com.project3.lms.review.infrastructure.KnownFacts;
import com.project3.lms.review.infrastructure.KnownFacts.FinishedCourse;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
class EventListeners {

    private final ObjectMapper json;
    private final KnownFacts facts;

    EventListeners(ObjectMapper json, KnownFacts facts) {
        this.json = json;
        this.facts = facts;
    }

    @KafkaListener(topics = Topics.ENROLLMENT_EVENTS)
    void onEnrollment(String message) throws JsonProcessingException {
        handle(message, Set.of("EnrollmentCompleted"), e -> facts.saveFinishedCourse(new FinishedCourse(
                e.required("enrollmentId").asLong(), UUID.fromString(e.required("learnerId").asText()), e.required("courseId").asLong())));
    }

    @KafkaListener(topics = Topics.COURSE_EVENTS)
    void onCourse(String message) throws JsonProcessingException {
        handle(message, Set.of("CoursePublished", "CourseUpdated"), e ->
                facts.saveTitle(e.required("courseId").asLong(), e.required("title").asText()));
    }

    private void handle(String message, Set<String> wanted, Consumer<JsonNode> action) throws JsonProcessingException {
        Event event = json.readValue(message, Event.class);
        if (wanted.contains(event.eventType())) {
            try (Trace.Scope trace = Trace.start(event.traceId())) {
                action.accept(event.payload());
            }
        }
    }
}
