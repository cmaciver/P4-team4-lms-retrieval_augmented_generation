package com.project3.lms.catalog.api;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SecurityTest extends ServiceTest {

    @Test
    void aRequestWithoutATokenIsRejectedWithTheSharedErrorShape() throws Exception {
        get("/api/v1/courses/mine", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.path").value("/api/v1/courses/mine"))
                .andExpect(jsonPath("$.timestamp", notNullValue()))
                .andExpect(jsonPath("$.traceId", notNullValue()));
    }

    @Test
    void anExpiredTokenIsRejected() throws Exception {
        get("/api/v1/courses", TestTokens.expired(1)).andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenFromAnotherIssuerIsRejected() throws Exception {
        get("/api/v1/courses", TestTokens.wrongIssuer(1)).andExpect(status().isUnauthorized());
    }

    @Test
    void aP2StyleNumericUserIdIsRejected() throws Exception {
        get("/api/v1/courses/mine", TestTokens.numericSubject(1)).andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenSignedWithAnotherSecretIsRejected() throws Exception {
        get("/api/v1/admin/courses", TestTokens.signedBySomeoneElse(1)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/v1/courses, LEARNER, 403",
            "POST, /api/v1/courses, TRAINER, 201",
            "POST, /api/v1/courses, ADMIN, 201",
            "GET, /api/v1/courses, LEARNER, 200",
            "GET, /api/v1/courses, TRAINER, 200",
            "GET, /api/v1/courses, ADMIN, 200",
            "GET, /api/v1/courses/categories, LEARNER, 200",
            "GET, /api/v1/courses/mine, LEARNER, 403",
            "GET, /api/v1/courses/mine, TRAINER, 200",
            "GET, /api/v1/admin/courses, LEARNER, 403",
            "GET, /api/v1/admin/courses, TRAINER, 403",
            "GET, /api/v1/admin/courses, ADMIN, 200",
            "PUT, /api/v1/courses/1, LEARNER, 403",
            "PATCH, /api/v1/courses/1/publish, LEARNER, 403",
            "PATCH, /api/v1/courses/1/archive, LEARNER, 403",
    })
    void eachRoleCanOnlyDoWhatTheRbacMatrixAllows(String method, String path, String role, int expected) throws Exception {
        String body = method.equals("GET") || method.equals("PATCH") ? null : course("Java", "Programming");
        call(method, path, TestTokens.token(1, "Someone", role), body).andExpect(status().is(expected));
    }

    @Test
    void aForbiddenRequestUsesTheSharedErrorShape() throws Exception {
        get("/api/v1/admin/courses", TestTokens.learner(1))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId", notNullValue()));
    }

    @Test
    void healthAndApiDocsAreOpen() throws Exception {
        get("/actuator/health", null).andExpect(status().isOk());
        get("/v3/api-docs", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/courses']").exists());
    }
}
