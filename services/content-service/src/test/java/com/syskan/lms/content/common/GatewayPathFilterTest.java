package com.syskan.lms.content.common;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class GatewayPathFilterTest {

    @Test
    void theRewrittenRequestLooksLikeAV1Request() throws Exception {
        HttpServletRequest seen = filter("/lms", "/lms/content/lessons/7");

        assertThat(seen.getRequestURI()).isEqualTo("/lms/api/v1/lessons/7");
        assertThat(seen.getServletPath()).isEqualTo("/api/v1/lessons/7");
        assertThat(seen.getPathInfo()).isNull();
        assertThat(seen.getRequestURL()).hasToString("http://localhost:80/lms/api/v1/lessons/7");
    }

    @Test
    void theBareRouteMapsToTheApiRoot() throws Exception {
        assertThat(filter("", "/content").getRequestURI()).isEqualTo("/api/v1");
    }

    @Test
    void anUnrelatedRequestIsPassedOnUntouched() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/lessons/7");

        assertThat(filter(request)).isSameAs(request);
    }

    private static HttpServletRequest filter(String contextPath, String uri) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setContextPath(contextPath);
        return filter(request);
    }

    private static HttpServletRequest filter(MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        new GatewayPathFilter().doFilter(request, new MockHttpServletResponse(), chain);
        return (HttpServletRequest) chain.getRequest();
    }
}
