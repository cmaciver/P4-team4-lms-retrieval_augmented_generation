package com.syskan.lms.content.api;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.syskan.lms.content.domain.CourseStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The team gateway forwards /api/content/x as /content/x. */
class GatewayPathTests extends ApiTest {

    @ParameterizedTest
    @ValueSource(strings = {"/content", "/content/v1", "/content/api/v1"})
    void theOutlineIsReachableThroughTheGatewayRoute(String prefix) throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);

        call(GET, prefix + "/courses/" + courseId + "/modules", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(courseId));
    }

    @Test
    void theContentAliasIsOpenLikeTheOutline() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);

        call(GET, "/api/v1/courses/" + courseId + "/content", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(courseId));
    }

    @Test
    void securityStillAppliesThroughTheGatewayRoute() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);

        call(POST, "/content/courses/" + courseId + "/modules", null, "{\"title\":\"x\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.path").value("/api/v1/courses/" + courseId + "/modules"));
        call(POST, "/content/courses/" + courseId + "/modules", learner, "{\"title\":\"x\"}")
                .andExpect(status().isForbidden());
        call(POST, "/content/courses/" + courseId + "/modules", trainer, "{\"title\":\"x\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void otherPathsAreLeftAlone() throws Exception {
        call(GET, "/contents/courses/1/modules", trainer, null).andExpect(status().isNotFound());
    }
}
