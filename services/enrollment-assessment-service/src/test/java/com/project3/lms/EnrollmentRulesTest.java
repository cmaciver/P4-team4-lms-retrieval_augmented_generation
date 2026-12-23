package com.project3.lms;

import com.project3.lms.application.mapper.EnrollmentMapper;
import com.project3.lms.application.service.EnrollmentService;
import com.project3.lms.infrastructure.messaging.kafka.listener.CourseCompletedListener;
import com.project3.lms.infrastructure.messaging.kafka.outbox.OutboxPublisher;
import com.project3.lms.security.JwtRoleConverter;
import com.project3.lms.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class EnrollmentRulesTest extends ServiceTest {

    @Autowired
    EnrollmentService enrollments;

    @Autowired
    EnrollmentMapper mapper;

    @Autowired
    OutboxPublisher publisher;

    @Autowired
    CourseCompletedListener completions;

    @Test
    void enrollingNeedsALearnerAndACourse() {
        assertThatThrownBy(() -> enrollments.enroll(null, JAVA)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> enrollments.enroll(LENA_ID, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theSagaReplyMustCarryTheRightSagaAndAKnownReason() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        String sagaId = (String) reply(id, null).get("sagaId");

        assertThatThrownBy(() -> enrollments.processCourseValidation(id, JAVA, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> enrollments.processCourseValidation(id, JAVA, " ", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> enrollments.processCourseValidation(id, JAVA, sagaId, "BAD", null))
                .isInstanceOf(IllegalArgumentException.class);

        enrollments.processCourseValidation(id, JAVA, sagaId, "COURSE_NOT_FOUND", null);
        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void onlyActiveEnrollmentsComplete() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();

        assertThatThrownBy(() -> enrollments.completeEnrollment(id)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void otherProgressEventsAreIgnored() throws Exception {
        long id = enrolled(LENA, JAVA);
        completions.handleProgressEvent(message("LessonCompleted", Map.of("learnerId", LENA_ID, "courseId", JAVA)));

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void aSendThatThrowsIsRecordedAndRetried() throws Exception {
        post(LENA, "/courses/" + JAVA + "/enrollments", null);
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException())
                .thenThrow(new RuntimeException(" "));

        publisher.publishPendingEvents();
        assertThat(jdbc.queryForObject("select last_error from outbox_events where event_type = 'ValidateCourse'",
                String.class)).isEqualTo("RuntimeException");
        publisher.publishPendingEvents();

        assertThat(jdbc.queryForObject("select last_error from outbox_events where event_type = 'ValidateCourse'",
                String.class)).isEqualTo("RuntimeException");
    }

    @Test
    void aTokenWithoutRolesHasNoAuthorities() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject(LENA_ID.toString()).build();

        assertThat(new JwtRoleConverter().convert(jwt)).isEmpty();
        assertThat(new JwtRoleConverter().convert(Jwt.withTokenValue("t").header("alg", "HS256")
                .subject(LENA_ID.toString()).claim("roles", java.util.List.of()).build())).isEmpty();
    }

    @Test
    void aShortSecretIsRefused() {
        SecurityConfig config = new SecurityConfig(new JwtRoleConverter());
        ReflectionTestUtils.setField(config, "jwtSecret", "short");

        assertThatThrownBy(config::jwtSecretKey).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void noEnrollmentMapsToNothing() {
        assertThat(mapper.toResponse(null)).isNull();
    }
}
