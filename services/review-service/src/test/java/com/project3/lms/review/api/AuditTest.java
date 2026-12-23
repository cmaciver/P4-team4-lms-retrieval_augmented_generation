package com.project3.lms.review.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class AuditTest extends ReviewTest {

    @Test
    void moderationIsAudited(CapturedOutput output) throws Exception {
        int id = review(20, 4);
        moderate(id, "APPROVED");
        moderate(id, "REJECTED");

        assertThat(output.getOut())
                .contains("AUDIT", "REVIEW_APPROVED reviewId=" + id + " by=" + TestTokens.id(1), "REVIEW_REJECTED reviewId=" + id + " by=" + TestTokens.id(1));
    }
}
