package com.project3.lms;

import com.project3.lms.application.service.SagaTimeout;
import com.project3.lms.domain.Enrollment;
import com.project3.lms.infrastructure.persistence.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class SagaTimeoutTest extends ServiceTest {

    @Autowired
    SagaTimeout timeout;

    @MockitoSpyBean
    EnrollmentRepository enrollments;

    @Test
    void anEnrollmentWithNoAnswerFor30SecondsIsRejected() throws Exception {
        long stale = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        long fresh = read(post(LEO, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        jdbc.update("update enrollments set enrolled_at = now() - interval 31 second where enrollment_id = ?", stale);

        timeout.rejectStaleEnrollments();

        get(LENA, "/enrollments/" + stale).andExpect(jsonPath("$.status").value("REJECTED"));
        get(LEO, "/enrollments/" + fresh).andExpect(jsonPath("$.status").value("PENDING"));
        assertThat(sent("EnrollmentCancelled")).singleElement()
                .satisfies(event -> assertThat(event.path("enrollmentId").asLong()).isEqualTo(stale));
    }

    @Test
    void theCheckRunsEverySecondSoTheTimeoutLandsNear30Seconds() throws Exception {
        Scheduled schedule = SagaTimeout.class.getMethod("rejectStaleEnrollments").getAnnotation(Scheduled.class);

        assertThat(schedule.fixedDelayString()).isEqualTo("${saga.timeout-check-ms:1000}");
    }

    @Test
    void aLateApprovalDoesNotReviveIt() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        jdbc.update("update enrollments set enrolled_at = now() - interval 31 second where enrollment_id = ?", id);
        timeout.rejectStaleEnrollments();

        hear("CourseValidated", reply(id, null));

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void anApprovalReadBeforeTheTimeoutDoesNotReviveIt() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        Map<String, Object> approval = reply(id, null);
        Enrollment readByTheListener = enrollments.findById(id).orElseThrow();
        jdbc.update("update enrollments set enrolled_at = now() - interval 31 second where enrollment_id = ?", id);
        timeout.rejectStaleEnrollments();

        doReturn(Optional.of(readByTheListener)).when(enrollments).findById(id);
        hear("CourseValidated", approval);

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(sent("EnrollmentConfirmed")).isEmpty();
    }

    @Test
    void twoReplicasThatSawTheSameEnrollmentSendOneEvent() throws Exception {
        long id = read(post(LENA, "/courses/" + JAVA + "/enrollments", null)).path("enrollmentId").asLong();
        jdbc.update("update enrollments set enrolled_at = now() - interval 31 second where enrollment_id = ?", id);
        List<Enrollment> seenByBoth = enrollments.findPendingOlderThan(30);

        timeout.rejectStaleEnrollments();
        doReturn(seenByBoth).when(enrollments).findPendingOlderThan(anyInt());
        timeout.rejectStaleEnrollments();

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(sent("EnrollmentCancelled")).singleElement()
                .satisfies(event -> assertThat(event.path("enrollmentId").asLong()).isEqualTo(id));
    }
}
