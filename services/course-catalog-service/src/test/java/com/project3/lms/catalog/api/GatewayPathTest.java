package com.project3.lms.catalog.api;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The team gateway strips /api before forwarding. */
class GatewayPathTest extends ServiceTest {

    @ParameterizedTest
    @ValueSource(strings = {"/catalog/courses", "/catalog/v1/courses", "/catalog/api/v1/courses"})
    void theCatalogueIsReachableThroughTheGatewayRoute(String path) throws Exception {
        long id = publishedCourse(TestTokens.trainer(70), "Gateway Java", "Programming");

        get(path + "/" + id, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(id));
    }

    @Test
    void securityStillAppliesThroughTheGatewayRoute() throws Exception {
        get("/catalog/courses/mine", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.path").value("/api/v1/courses/mine"));
        get("/catalog/admin/courses", TestTokens.learner(71)).andExpect(status().isForbidden());
    }

    @Test
    void aTrainerCanCreateACourseThroughTheGatewayRoute() throws Exception {
        call("POST", "/catalog/courses", TestTokens.trainer(72), course("Gateway Spring", "Programming"))
                .andExpect(status().isCreated());
    }

    @Test
    void otherPathsAreLeftAlone() throws Exception {
        get("/catalogue/courses", TestTokens.trainer(73)).andExpect(status().isNotFound());
    }
}
