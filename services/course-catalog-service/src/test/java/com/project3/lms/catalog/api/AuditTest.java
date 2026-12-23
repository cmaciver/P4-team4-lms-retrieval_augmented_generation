package com.project3.lms.catalog.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class AuditTest extends ServiceTest {

    @Test
    void publishAndArchiveAreAudited(CapturedOutput output) throws Exception {
        long id = createCourse(TestTokens.trainer(10), "Audited", "Programming");
        patch("/api/v1/courses/" + id + "/publish", TestTokens.trainer(10));
        patch("/api/v1/courses/" + id + "/archive", TestTokens.admin(1));

        assertThat(output.getOut())
                .contains("AUDIT", "COURSE_PUBLISHED courseId=" + id + " by=" + TestTokens.id(10), "COURSE_ARCHIVED courseId=" + id + " by=" + TestTokens.id(1));
    }
}
