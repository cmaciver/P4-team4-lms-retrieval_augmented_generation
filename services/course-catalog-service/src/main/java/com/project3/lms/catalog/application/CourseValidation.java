package com.project3.lms.catalog.application;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.project3.lms.catalog.domain.Course;
import com.project3.lms.catalog.infrastructure.CourseRepository;
import com.project3.lms.catalog.infrastructure.messaging.Event;
import com.project3.lms.catalog.infrastructure.messaging.Outbox;
import com.project3.lms.catalog.infrastructure.messaging.Topics;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.JsonNode;

/** Answers the saga course check. */
@Service
public class CourseValidation {

    record Reply(String sagaId, long enrollmentId, long courseId, String reason) {
    }

    private final CourseRepository courses;
    private final Outbox outbox;

    CourseValidation(CourseRepository courses, Outbox outbox) {
        this.courses = courses;
        this.outbox = outbox;
    }

    @Transactional
    public void answer(Event command) {
        // same command gives the same reply
        UUID replyId = UUID.nameUUIDFromBytes(("reply-to-" + command.eventId()).getBytes(StandardCharsets.UTF_8));
        if (outbox.resend(replyId)) {
            return;
        }
        JsonNode asked = command.payload();
        long enrollmentId = asked.required("enrollmentId").asLong();
        long courseId = asked.required("courseId").asLong();
        String problem = courses.findById(courseId).map(CourseValidation::problemWith).orElse("COURSE_NOT_FOUND");
        boolean valid = problem.isEmpty();

        outbox.append(replyId, Topics.VALIDATION_REPLIES, String.valueOf(enrollmentId),
                valid ? "CourseValidated" : "CourseRejected",
                new Reply(asked.path("sagaId").asText(), enrollmentId, courseId, valid ? null : problem));
    }

    private static String problemWith(Course course) {
        return course.isPublished() ? "" : "COURSE_NOT_PUBLISHED";
    }
}
