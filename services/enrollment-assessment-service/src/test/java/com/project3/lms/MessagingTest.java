package com.project3.lms;

import com.project3.lms.infrastructure.messaging.kafka.outbox.OutboxPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MessagingTest extends ServiceTest {

    @Autowired
    OutboxPublisher publisher;

    // ---- local copies ----

    @Test
    void weFollowACourseFromDraftToArchive() throws Exception {
        assertThat(courseRow(DRAFT)).isEqualTo("Coming soon/DRAFT");
        hear("CoursePublished", course(DRAFT, "Coming soon"));
        hear("CourseUpdated", course(DRAFT, "Here now"));   // an edit keeps it published
        assertThat(courseRow(DRAFT)).isEqualTo("Here now/PUBLISHED");
        hear("CourseArchived", course(DRAFT, "Here now"));
        assertThat(courseRow(DRAFT)).isEqualTo("Here now/ARCHIVED");
    }

    @Test
    void aRepeatedMessageIsIgnored() throws Exception {
        String old = message("CourseUpdated", course(JAVA, "Old title"));
        hear(old);
        hear("CourseUpdated", course(JAVA, "New title"));
        hear(old);
        assertThat(courseRow(JAVA)).isEqualTo("New title/PUBLISHED");
    }

    @Test
    void eventsWeDontUseAreIgnored() throws Exception {
        hear("SomethingNew", Map.of("courseId", JAVA));
        hear("LessonCompleted", Map.of("learnerId", UUID.randomUUID(), "courseId", JAVA, "completionPercent", 10));
        assertThat(courseRow(JAVA)).isEqualTo("Java 101/PUBLISHED");
    }

    // ---- saga replies ----

    @Test
    void aReplyForAnotherSagaIsRefused() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        Map<String, Object> reply = reply(id, null);
        reply.put("sagaId", UUID.randomUUID().toString());

        assertThatThrownBy(() -> hear("CourseValidated", reply)).isInstanceOf(IllegalStateException.class);
        assertThat(sent("EnrollmentConfirmed")).isEmpty();
    }

    // ---- outbox ----

    @Test
    void aMessageIsSentOnceAndRetriedUntilKafkaTakesIt() throws Exception {
        post(LENA, "/courses/" + JAVA + "/enrollments", null).andExpect(status().isAccepted());
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka is down")))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishPendingEvents();   // fails
        publisher.publishPendingEvents();   // works
        publisher.publishPendingEvents();   // nothing left

        verify(kafka, times(2)).send(eq("enrollment.commands"), anyString(), contains("ValidateCourse"));
    }

    private String courseRow(long courseId) {
        return jdbc.queryForObject("select concat(title, '/', status) from course_ref where course_id = ?",
                String.class, courseId);
    }
}
