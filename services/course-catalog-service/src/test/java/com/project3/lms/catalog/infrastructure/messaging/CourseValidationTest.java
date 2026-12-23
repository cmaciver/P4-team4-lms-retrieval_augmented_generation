package com.project3.lms.catalog.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import com.project3.lms.catalog.infrastructure.messaging.KafkaProbe.Received;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

class CourseValidationTest extends ServiceTest {

    private static final String COMMANDS = "enrollment.commands";
    private static final String TINA = TestTokens.trainer(10);

    @Autowired
    KafkaTemplate<String, String> kafka;

    KafkaProbe replies;

    @BeforeEach
    void listen() {
        replies = new KafkaProbe(brokers(), "enrollment.events");
    }

    @AfterEach
    void stopListening() {
        replies.close();
    }

    @Test
    void aPublishedCourseIsValid() throws Exception {
        long courseId = publishedCourse(TINA, "Java", "Programming");

        Received reply = ask(UUID.randomUUID().toString(), 501, courseId, 1).getFirst();

        assertThat(reply.type()).isEqualTo("CourseValidated");
        EventContracts.check(reply);
        assertThat(reply.key()).isEqualTo("501");
        assertThat(reply.payload().path("enrollmentId").asLong()).isEqualTo(501);
        assertThat(reply.payload().path("courseId").asLong()).isEqualTo(courseId);
        assertThat(reply.payload().path("sagaId").asText()).isEqualTo("saga-501");
        assertThat(reply.event().path("traceId").asText()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(reply.traceparent()).matches("00-4bf92f3577b34da6a3ce929d0e0e4736-[0-9a-f]{16}-01");
    }

    @Test
    void aDraftIsRejectedWithAReason() throws Exception {
        long courseId = createCourse(TINA, "Java", "Programming");

        Received reply = ask(UUID.randomUUID().toString(), 502, courseId, 1).getFirst();

        assertThat(reply.type()).isEqualTo("CourseRejected");
        assertThat(reply.payload().path("reason").asText()).isEqualTo("COURSE_NOT_PUBLISHED");
        EventContracts.check(reply);
    }

    @Test
    void aMissingCourseIsRejectedWithAReason() {
        Received reply = ask(UUID.randomUUID().toString(), 503, 999, 1).getFirst();

        assertThat(reply.type()).isEqualTo("CourseRejected");
        assertThat(reply.payload().path("reason").asText()).isEqualTo("COURSE_NOT_FOUND");
    }

    @Test
    void askingTwiceGetsTheSameAnswerEvenIfTheCourseChangedInBetween() throws Exception {
        long courseId = publishedCourse(TINA, "Java", "Programming");
        String commandId = UUID.randomUUID().toString();

        ask(commandId, 504, courseId, 1);
        patch("/api/v1/courses/" + courseId + "/archive", TINA);
        List<Received> answers = ask(commandId, 504, courseId, 2);

        assertThat(answers).extracting(Received::type).containsOnly("CourseValidated");
        assertThat(answers).extracting(r -> r.event().path("eventId").asText()).containsOnly(
                answers.getFirst().event().path("eventId").asText());
    }

    @Test
    void aMessageThatCannotBeReadIsSetAsideAndTheNextOneStillWorks() {
        String broken = "not json " + UUID.randomUUID();
        try (KafkaProbe deadLetters = new KafkaProbe(brokers(), COMMANDS + ".DLT")) {
            kafka.send(COMMANDS, "505", broken);

            assertThat(deadLetters.awaitRaw(broken)).isEqualTo(broken);
        }
        assertThat(ask(UUID.randomUUID().toString(), 506, 999, 1)).hasSize(1);
    }

    @Test
    void otherCommandsOnTheTopicAreIgnored() {
        kafka.send(COMMANDS, "507", KafkaProbe.event(UUID.randomUUID().toString(), "SomethingElse", "{}"));

        assertThat(ask(UUID.randomUUID().toString(), 507, 999, 1)).hasSize(1);
    }

    private List<Received> ask(String commandId, long enrollmentId, long courseId, int expectedReplies) {
        kafka.send(COMMANDS, String.valueOf(enrollmentId), KafkaProbe.event(commandId, "ValidateCourse", """
                {"sagaId": "saga-%d", "enrollmentId": %d, "courseId": %d}""".formatted(enrollmentId, enrollmentId, courseId)));
        return replies.await(expectedReplies, r -> r.payload().path("enrollmentId").asLong() == enrollmentId);
    }
}
