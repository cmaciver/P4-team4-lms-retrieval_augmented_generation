package com.syskan.lms.content.infrastructure.messaging;

import static com.syskan.lms.content.KafkaTestSupport.awaitRecord;
import static com.syskan.lms.content.TestEvents.envelope;
import static com.syskan.lms.content.TestEvents.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.application.ProgressEventPublisher;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.domain.event.LessonCompleted;
import com.syskan.lms.content.infrastructure.persistence.CourseRefRepository;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** The whole path through a real Kafka broker: other teams' messages in, our messages out. */
class KafkaEndToEndTests extends IntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(30);

    @Autowired KafkaTemplate<String, String> kafkaTemplate;
    @Autowired CourseRefRepository courses;
    @Autowired EnrolmentRefRepository enrolments;
    @Autowired ProgressEventPublisher publisher;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    @Test
    void coursePublishedOnKafkaReachesCourseRef() throws Exception {
        Long courseId = TestEvents.id();

        send("course.events", courseId, json(envelope("CoursePublished",
                Map.of("courseId", courseId, "trainerId", UUID.randomUUID()))));

        await().atMost(WAIT).until(() -> courses.findById(courseId).isPresent());
        assertThat(courses.findById(courseId).orElseThrow().getStatus()).isEqualTo(CourseStatus.PUBLISHED);
    }

    @Test
    void enrollmentConfirmedOnKafkaReachesEnrolmentRef() throws Exception {
        Long courseId = TestEvents.id();
        UUID learnerId = UUID.randomUUID();

        send("enrollment.events", learnerId, json(envelope("EnrollmentConfirmed",
                Map.of("enrollmentId", TestEvents.id(), "learnerId", learnerId, "courseId", courseId))));

        EnrolmentRefId id = EnrolmentRefId.of(courseId, learnerId);
        await().atMost(WAIT).until(() -> enrolments.findById(id).isPresent());
        assertThat(enrolments.findById(id).orElseThrow().getStatus()).isEqualTo(EnrolmentStatus.CONFIRMED);
    }

    @Test
    void initializeProgressCommandGetsAReplyOnProgressReplies() throws Exception {
        Long enrollmentId = TestEvents.id();

        send("progress.commands", enrollmentId, json(envelope("InitializeProgress", Map.of(
                "sagaId", TestEvents.id(), "enrollmentId", enrollmentId,
                "learnerId", UUID.randomUUID(), "courseId", TestEvents.id()))));

        ConsumerRecord<String, String> reply = awaitRecord(kafka.getBootstrapServers(), "enrollment.events",
                r -> enrollmentId.toString().equals(r.key()) && r.value().contains("ProgressInitialization"));
        assertThat(reply.value()).contains("ProgressInitializationFailed").contains("COURSE_NOT_FOUND");
    }

    @Test
    void lessonCompletedIsRelayedFromOutboxToKafka() throws Exception {
        UUID learnerId = UUID.randomUUID();
        Long lessonId = TestEvents.id();

        tx.executeWithoutResult(status -> publisher.lessonCompleted(new LessonCompleted(learnerId,
                TestEvents.id(), TestEvents.id(), lessonId, Instant.now(), 100)));

        ConsumerRecord<String, String> record = awaitRecord(kafka.getBootstrapServers(), "progress.events",
                r -> learnerId.toString().equals(r.key()));
        JsonNode sent = TestEvents.MAPPER.readTree(record.value());
        assertThat(sent.get("eventType").asText()).isEqualTo("LessonCompleted");
        assertThat(sent.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(sent.at("/payload/lessonId").asText()).isEqualTo(lessonId.toString());
        await().atMost(WAIT).until(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE message_key = ? AND published_at IS NOT NULL",
                Integer.class, learnerId.toString()) == 1);
    }

    @Test
    void malformedMessageGoesStraightToDeadLetterTopic() throws Exception {
        String key = String.valueOf(TestEvents.id());

        kafkaTemplate.send("course.events", key, "this is not json").get();

        ConsumerRecord<String, String> dead = awaitRecord(kafka.getBootstrapServers(), "course.events.DLT",
                r -> key.equals(r.key()));
        assertThat(dead.value()).isEqualTo("this is not json");
        assertThat(dead.headers().lastHeader("kafka_dlt-exception-fqcn")).isNotNull();
    }

    @Test
    void messageMissingRequiredFieldGoesToDeadLetterTopic() throws Exception {
        UUID learnerId = UUID.randomUUID();

        send("enrollment.events", learnerId, json(envelope("EnrollmentConfirmed",
                Map.of("learnerId", learnerId))));

        awaitRecord(kafka.getBootstrapServers(), "enrollment.events.DLT", r -> learnerId.toString().equals(r.key()));
    }

    private void send(String topic, Object key, String value) throws Exception {
        kafkaTemplate.send(topic, key.toString(), value).get();
    }
}
