package com.project3.lms.catalog.infrastructure.messaging;

import java.util.function.Consumer;

import com.project3.lms.catalog.application.CourseNumbers;
import com.project3.lms.catalog.application.CourseValidation;
import com.project3.lms.catalog.common.Trace;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
class EventListeners {

    private final ObjectMapper json;
    private final CourseValidation validation;
    private final CourseNumbers numbers;

    EventListeners(ObjectMapper json, CourseValidation validation, CourseNumbers numbers) {
        this.json = json;
        this.validation = validation;
        this.numbers = numbers;
    }

    @KafkaListener(topics = Topics.VALIDATION_COMMANDS)
    void onCommand(String message) throws JsonProcessingException {
        handle(message, event -> {
            if (event.eventType().equals("ValidateCourse")) {
                validation.answer(event);
            }
        });
    }

    @KafkaListener(topics = Topics.ENROLLMENT_EVENTS)
    void onEnrollment(String message) throws JsonProcessingException {
        handle(message, event -> {
            switch (event.eventType()) {
                case "EnrollmentConfirmed" -> numbers.enrolled(event.payload());
                case "EnrollmentCompleted" -> numbers.completed(event.payload());
                case "EnrollmentCancelled" -> numbers.cancelled(event.payload());
                default -> { }
            }
        });
    }

    @KafkaListener(topics = Topics.REVIEW_EVENTS)
    void onReview(String message) throws JsonProcessingException {
        handle(message, event -> {
            switch (event.eventType()) {
                case "CourseRatingChanged" -> numbers.rated(event.payload(), event.occurredAt());
                case "ReviewCreated" -> numbers.reviewed(event.payload());
                case "ReviewDeleted" -> numbers.reviewDeleted(event.payload());
                default -> { }
            }
        });
    }

    private void handle(String message, Consumer<Event> action) throws JsonProcessingException {
        Event event = json.readValue(message, Event.class);
        try (Trace.Scope trace = Trace.start(event.traceId())) {
            action.accept(event);
        }
    }
}
