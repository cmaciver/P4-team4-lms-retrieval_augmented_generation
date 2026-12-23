package com.project3.lms;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class SagaReplyTest extends ServiceTest {

    @Test
    void malformedRepliesAreRefused() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        Map<String, Object> good = reply(id, null);

        assertRefused(message("CourseValidated", without(good, "sagaId")));
        assertRefused(message("CourseValidated", with(good, "sagaId", " ")));
        assertRefused(message("CourseValidated", without(good, "enrollmentId")));
        assertRefused(message("CourseValidated", without(good, "courseId")));
        assertRefused(message("CourseRejected", good));
        assertRefused(message("CourseValidated", with(good, "reason", "COURSE_ON_FIRE")));
        assertRefused(message("CourseValidated", with(good, "courseId", DRAFT)));
        assertRefused(json.writeValueAsString(Map.of("eventId", "e1", "eventType", "CourseValidated", "schemaVersion", 2,
                "payload", good)));
        assertRefused(json.writeValueAsString(Map.of("eventId", "", "eventType", "CourseValidated", "schemaVersion", 1,
                "payload", good)));
        assertRefused(json.writeValueAsString(Map.of("eventId", "e2", "eventType", "CourseValidated", "schemaVersion", 1)));
        assertRefused("not json");
        assertRefused(json.writeValueAsString(Map.of("eventType", "CourseValidated", "schemaVersion", 1, "payload", good)));

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void aLateReplyAfterApprovalChangesNothing() throws Exception {
        long id = enrolled(LENA, JAVA);

        hear("CourseRejected", reply(id, "COURSE_NOT_PUBLISHED"));

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void aMissingCourseIsARejection() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();

        hear("CourseRejected", reply(id, "COURSE_NOT_FOUND"));

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void otherEventTypesOnTheTopicAreIgnored() throws Exception {
        sagaReplies.handleCourseValidated(message("ValidateCourse", Map.of("courseId", JAVA)));
        sagaReplies.handleCourseValidated(json.writeValueAsString(Map.of("eventId", "e3")));
        sagaReplies.handleCourseValidated("null");
    }

    private void assertRefused(String message) {
        assertThatThrownBy(() -> sagaReplies.handleCourseValidated(message)).isInstanceOf(IllegalStateException.class);
    }

    private static Map<String, Object> without(Map<String, Object> reply, String key) {
        Map<String, Object> copy = new HashMap<>(reply);
        copy.remove(key);
        return copy;
    }

    private static Map<String, Object> with(Map<String, Object> reply, String key, Object value) {
        Map<String, Object> copy = new HashMap<>(reply);
        copy.put(key, value);
        return copy;
    }
}
