package com.project3.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.infrastructure.messaging.kafka.listener.CourseCompletedListener;
import com.project3.lms.infrastructure.messaging.kafka.listener.CourseValidatedListener;
import com.project3.lms.infrastructure.messaging.kafka.listener.ReferenceDataListener;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * The whole service over HTTP, on a real MySQL (Testcontainers, or TEST_DB_URL).
 * There is no Kafka: tests hand messages to the listeners, and read what we'd send from the outbox.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ServiceTest {

    static final long JAVA = 1;       // published, taught by Tom
    static final long DRAFT = 2;      // a draft, taught by Tom
    static final long MODULE = 5;

    static final UUID TOM_ID = UUID.randomUUID();
    static final UUID LENA_ID = UUID.randomUUID();
    static final UUID LEO_ID = UUID.randomUUID();

    static final String TOM = TestTokens.token(TOM_ID, "TRAINER");
    static final String TINA = TestTokens.token(UUID.randomUUID(), "TRAINER");   // teaches neither course
    static final String ADA = TestTokens.token(UUID.randomUUID(), "ADMIN");
    static final String LENA = TestTokens.token(LENA_ID, "LEARNER");
    static final String LEO = TestTokens.token(LEO_ID, "LEARNER");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Autowired
    CourseValidatedListener sagaReplies;

    @Autowired
    CourseCompletedListener courseCompletions;

    @Autowired
    ReferenceDataListener referenceData;

    @MockitoBean
    KafkaTemplate<String, String> kafka;

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        registry.add("lms.jwt.secret", () -> TestTokens.SECRET);
        String url = System.getenv("TEST_DB_URL");
        if (url != null) {
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv("TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv("TEST_DB_PASSWORD"));
        } else {
            registry.add("spring.datasource.url", () -> Docker.MYSQL.getJdbcUrl());
            registry.add("spring.datasource.username", () -> Docker.MYSQL.getUsername());
            registry.add("spring.datasource.password", () -> Docker.MYSQL.getPassword());
        }
    }

    private static final class Docker {
        static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

        static {
            MYSQL.start();
        }
    }

    @BeforeEach
    void startWithTwoCourses() throws Exception {
        for (String table : List.of("attempt_answers", "attempts", "answers", "questions", "assessments",
                "enrollments", "outbox_events", "processed_messages", "course_ref", "user_ref")) {
            jdbc.execute("delete from " + table);
        }
        hear("CoursePublished", course(JAVA, "Java 101"));
        hear("CourseUpdated", course(DRAFT, "Coming soon"));
        hear("UserRegistered", Map.of("userId", LENA_ID, "fullName", "Lena Learner", "email", "lena@lms.test"));
        hear("UserRegistered", Map.of("userId", LEO_ID, "fullName", "Leo Learner", "email", "leo@lms.test"));
    }

    static Map<String, Object> course(long id, String title) {
        return Map.of("courseId", id, "title", title, "trainerId", TOM_ID);
    }

    // ---- HTTP ----

    ResultActions get(String token, String path) throws Exception {
        return call("GET", token, path, null);
    }

    ResultActions post(String token, String path, Object body) throws Exception {
        return call("POST", token, path, body);
    }

    ResultActions patch(String token, String path, Object body) throws Exception {
        return call("PATCH", token, path, body);
    }

    ResultActions call(String method, String token, String path, Object body) throws Exception {
        var request = request(HttpMethod.valueOf(method), URI.create("/api/v1" + path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    // ---- messages ----

    /** Delivers an event to whichever listener reads it. */
    void hear(String type, Map<String, ?> payload) throws Exception {
        hear(message(type, payload));
    }

    void hear(String message) throws Exception {
        switch (json.readTree(message).path("eventType").asText()) {
            case "CourseValidated", "CourseRejected" -> sagaReplies.handleCourseValidated(message);
            case "CourseCompleted" -> courseCompletions.handleProgressEvent(message);
            default -> referenceData.handle(message);
        }
    }

    String message(String type, Map<String, ?> payload) throws Exception {
        Map<String, Object> event = new HashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("eventType", type);
        event.put("schemaVersion", 1);
        event.put("occurredAt", "2026-12-19T12:00:00Z");
        event.put("traceId", null);
        event.put("payload", payload);
        return json.writeValueAsString(event);
    }

    /** Payloads of this type waiting in the outbox. */
    List<JsonNode> sent(String type) {
        return jdbc.queryForList("select payload from outbox_events where event_type = ?", String.class, type)
                .stream().map(this::payloadOf).toList();
    }

    private JsonNode payloadOf(String message) {
        try {
            return json.readTree(message).path("payload");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- steps many tests start from ----

    /** Enrolls and has the catalog approve it. Returns the enrollment id. */
    long enrolled(String token, long courseId) throws Exception {
        long id = read(post(token, "/courses/" + courseId + "/enrollments", null)).path("enrollmentId").asLong();
        hear("CourseValidated", reply(id, null));
        return id;
    }

    /** The catalog's answer to the ValidateCourse command for this enrollment. */
    Map<String, Object> reply(long enrollmentId, String reason) {
        JsonNode asked = sent("ValidateCourse").stream()
                .filter(command -> command.path("enrollmentId").asLong() == enrollmentId)
                .findFirst().orElseThrow();
        Map<String, Object> reply = new HashMap<>();
        reply.put("sagaId", asked.path("sagaId").asText());
        reply.put("enrollmentId", enrollmentId);
        reply.put("courseId", asked.path("courseId").asLong());
        reply.put("reason", reason);
        return reply;
    }

    /** Two questions; the right answers are A, then B. */
    static Map<String, Object> quiz(String title) {
        Map<String, Object> quiz = new HashMap<>();
        quiz.put("title", title);
        quiz.put("moduleId", MODULE);
        quiz.put("passScore", 70);
        quiz.put("questions", List.of(question("Pick A", true, false), question("Pick B", false, true)));
        return quiz;
    }

    static Map<String, Object> question(String text, boolean aIsRight, boolean bIsRight) {
        return Map.of("text", text, "options", List.of(
                Map.of("text", "A", "correct", aIsRight),
                Map.of("text", "B", "correct", bIsRight)));
    }

    JsonNode savedQuiz(String title) throws Exception {
        return read(post(TOM, "/courses/" + JAVA + "/assessments", quiz(title)));
    }

    /** An answer to each question: 0 for its first option, 1 for its second. */
    static Map<String, Object> answers(JsonNode quiz, int... picks) {
        List<Map<String, Long>> answers = new java.util.ArrayList<>();
        for (int i = 0; i < picks.length; i++) {
            JsonNode question = quiz.path("questions").path(i);
            answers.add(answer(question.path("questionId").asLong(),
                    question.path("options").path(picks[i]).path("optionId").asLong()));
        }
        return Map.of("answers", answers);
    }

    static Map<String, Long> answer(long questionId, long optionId) {
        return Map.of("questionId", questionId, "selectedOptionId", optionId);
    }

    static String assessment(JsonNode quiz) {
        return "/assessments/" + quiz.path("assessmentId").asLong();
    }
}
