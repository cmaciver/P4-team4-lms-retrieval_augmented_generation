package com.syskan.lms.content.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.mock.web.MockHttpServletRequest;

/** The cases that are hard to trigger through HTTP. */
class ErrorHandlerTest {

    private final ErrorHandler handler = new ErrorHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/v1/lessons/1");

    @Test
    void concurrentEditIs409() {
        var response = handler.handle(new OptimisticLockingFailureException("stale"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().code()).isEqualTo("CHANGED_BY_SOMEONE_ELSE");
    }

    @Test
    void unexpectedErrorIs500WithoutDetails() {
        var response = handler.handle(new IllegalStateException("secret detail"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().message()).doesNotContain("secret");
        assertThat(response.getBody().path()).isEqualTo("/api/v1/lessons/1");
    }
}
