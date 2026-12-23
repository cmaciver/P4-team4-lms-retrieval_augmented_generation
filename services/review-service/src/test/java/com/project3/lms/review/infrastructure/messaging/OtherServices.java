package com.project3.lms.review.infrastructure.messaging;

import static org.awaitility.Awaitility.await;

import com.project3.lms.review.TestTokens;
import java.time.Duration;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

/** Fakes events from M2 and M4. */
public record OtherServices(KafkaTemplate<String, String> kafka, JdbcTemplate jdbc) {

    public void learnerFinishedCourse(long enrollmentId, long learnerId, long courseId) {
        send("enrollment.events", learnerId, "EnrollmentCompleted", """
                {"enrollmentId": %d, "learnerId": "%s", "courseId": %d}""".formatted(enrollmentId, TestTokens.id(learnerId), courseId));
        waitFor("select count(*) from eligibility_projection where enrollment_id = ?", enrollmentId);
    }

    public void coursePublished(long courseId, String title) {
        send("course.events", courseId, "CoursePublished", """
                {"courseId": %d, "title": "%s", "trainerId": "%s"}""".formatted(courseId, title, TestTokens.id(10)));
        waitFor("select count(*) from course_title where title = ?", title);
    }

    public void courseUpdated(long courseId, String title) {
        send("course.events", courseId, "CourseUpdated", """
                {"courseId": %d, "title": "%s", "trainerId": "%s"}""".formatted(courseId, title, TestTokens.id(10)));
        waitFor("select count(*) from course_title where title = ?", title);
    }

    public void send(String topic, long key, String type, String payload) {
        kafka.send(topic, String.valueOf(key), KafkaProbe.event(UUID.randomUUID().toString(), type, payload));
    }

    private void waitFor(String countQuery, Object value) {
        await().atMost(Duration.ofSeconds(20)).until(() -> jdbc.queryForObject(countQuery, Long.class, value) == 1);
    }
}
