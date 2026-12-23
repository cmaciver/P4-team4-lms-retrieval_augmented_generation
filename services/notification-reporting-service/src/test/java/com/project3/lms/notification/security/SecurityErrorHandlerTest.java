package com.project3.lms.notification.security;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityErrorHandlerTest {

    private final SecurityErrorHandler handler = new SecurityErrorHandler();

    @Test
    void missingOrBadTokenIs401WithStandardBody() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.commence(new MockHttpServletRequest("GET", "/api/v1/notifications"), response, new BadCredentialsException("x"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString())
                .contains("\"status\":401", "\"code\":\"UNAUTHORIZED\"", "\"path\":\"/api/v1/notifications\"")
                .doesNotContain("traceId");
    }

    @Test
    void wrongRoleIs403AndCarriesTheTraceId() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MDC.put("traceId", "trace-9");
        try {
            handler.handle(new MockHttpServletRequest("GET", "/api/v1/admin/reports/summary"), response, new AccessDeniedException("x"));
        } finally {
            MDC.clear();
        }

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"status\":403", "\"code\":\"FORBIDDEN\"", "\"traceId\":\"trace-9\"");
    }

    @Test
    void quotesInThePathAreEscaped() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.commence(new MockHttpServletRequest("GET", "/a\"b"), response, new BadCredentialsException("x"));

        assertThat(response.getContentAsString()).contains("\"path\":\"/a\\\"b\"");
    }
}
