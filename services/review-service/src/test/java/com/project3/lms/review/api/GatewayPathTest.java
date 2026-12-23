package com.project3.lms.review.api;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The team gateway strips /api before forwarding. */
class GatewayPathTest extends ReviewTest {

    @ParameterizedTest
    @ValueSource(strings = {"/review", "/review/v1", "/review/api/v1"})
    void aLearnerCanReviewThroughTheGatewayRoute(String prefix) throws Exception {
        long enrollmentId = finishedCourse(40);
        String token = TestTokens.learner(40);

        call("POST", prefix + "/enrollments/" + enrollmentId + "/reviews", token, body(4, "Through the gateway"))
                .andExpect(status().isCreated());
        get(prefix + "/courses/" + courseId + "/reviews", token)
                .andExpect(jsonPath("$.content[0].comment").value("Through the gateway"));
    }

    @Test
    void securityStillAppliesThroughTheGatewayRoute() throws Exception {
        get("/review/admin/reviews", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.path").value("/api/v1/admin/reviews"));
        get("/review/admin/reviews", LEO).andExpect(status().isForbidden());
        get("/review/admin/reviews", ADMIN).andExpect(status().isOk());
    }

    @Test
    void aP2StyleNumericUserIdIsRejected() throws Exception {
        get("/api/v1/admin/reviews", TestTokens.numericSubject(1)).andExpect(status().isUnauthorized());
    }

    @Test
    void otherPathsAreLeftAlone() throws Exception {
        get("/reviewz/admin/reviews", ADMIN).andExpect(status().isNotFound());
    }
}
