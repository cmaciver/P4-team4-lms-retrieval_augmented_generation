package com.project3.lms.infrastructure.messaging.kafka.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.domain.CourseRef;
import com.project3.lms.domain.UserRef;
import com.project3.lms.infrastructure.messaging.kafka.inbox.InboxService;
import com.project3.lms.infrastructure.persistence.CourseRefRepository;
import com.project3.lms.infrastructure.persistence.EnrollmentRepository;
import com.project3.lms.infrastructure.persistence.UserRefRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Keeps our copies of courses, user names and lesson progress up to date, so listing enrollments
 * and assessments never has to call another service.
 * It has its own consumer group, so on first start it reads these topics from the beginning.
 */
@Component
public class ReferenceDataListener {

    private final ObjectMapper objectMapper;
    private final InboxService inboxService;
    private final CourseRefRepository courses;
    private final UserRefRepository users;
    private final EnrollmentRepository enrollments;

    public ReferenceDataListener(
            ObjectMapper objectMapper,
            InboxService inboxService,
            CourseRefRepository courses,
            UserRefRepository users,
            EnrollmentRepository enrollments
    ) {
        this.objectMapper = objectMapper;
        this.inboxService = inboxService;
        this.courses = courses;
        this.users = users;
        this.enrollments = enrollments;
    }

    @KafkaListener(
            topics = {"course.events", "identity.user.events", "progress.events"},
            groupId = "${spring.kafka.consumer.group-id}-reference-data"
    )
    public void handle(String message) throws JsonProcessingException {
        JsonNode event = objectMapper.readTree(message);
        JsonNode payload = event.path("payload");

        Runnable change = switch (event.path("eventType").asText()) {
            case "CoursePublished" -> () -> saveCourse(payload, "PUBLISHED");
            case "CourseArchived" -> () -> saveCourse(payload, "ARCHIVED");
            // Also sent when a course is created, which is how we first hear of a draft
            case "CourseUpdated" -> () -> saveCourse(payload, null);
            case "UserRegistered" -> () -> users.save(new UserRef(
                    UUID.fromString(payload.required("userId").asText()),
                    payload.path("fullName").asText(null),
                    payload.path("email").asText(null)));
            case "LessonCompleted" -> () -> saveProgress(payload);
            default -> null;
        };

        if (change != null) {
            inboxService.processOnce(event.required("eventId").asText(), change);
        }
    }

    private void saveCourse(JsonNode payload, String newStatus) {
        Long courseId = payload.required("courseId").asLong();
        String status = newStatus != null ? newStatus
                : courses.findById(courseId).map(CourseRef::getStatus).orElse("DRAFT");
        courses.save(new CourseRef(
                courseId,
                payload.required("title").asText(),
                UUID.fromString(payload.required("trainerId").asText()),
                status));
    }

    private void saveProgress(JsonNode payload) {
        enrollments.findByUserIdAndCourseId(
                        UUID.fromString(payload.required("learnerId").asText()),
                        payload.required("courseId").asLong())
                .ifPresent(enrollment -> enrollment.setProgressPercent(
                        payload.path("completionPercent").asInt(enrollment.getProgressPercent())));
    }
}
