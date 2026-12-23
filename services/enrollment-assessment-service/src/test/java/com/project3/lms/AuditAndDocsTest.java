package com.project3.lms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
class AuditAndDocsTest extends ServiceTest {

    @Test
    void confirmAndRejectAreAudited(CapturedOutput output) throws Exception {
        long confirmed = enrolled(LENA, JAVA);
        long rejected = read(post(LEO, "/courses/" + DRAFT + "/enrollments", null)).path("enrollmentId").asLong();
        hear("CourseRejected", reply(rejected, "COURSE_NOT_PUBLISHED"));

        assertThat(output.getOut())
                .contains("ENROLLMENT_CONFIRMED enrollmentId=" + confirmed + " learnerId=" + LENA_ID)
                .contains("ENROLLMENT_REJECTED enrollmentId=" + rejected + " learnerId=" + LEO_ID
                        + " courseId=" + DRAFT + " reason=COURSE_NOT_PUBLISHED");
    }

    @Test
    void apiDocsArePublic() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/assessments/{assessmentId}/questions/ai-draft']").exists());
    }
}
