package com.project3.lms.notification.common;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/notifications/1");

    @Test
    void mapsEachExceptionToItsStatusAndCode() {
        assertError(handler.notFound(new ResourceNotFoundException("nope"), request), HttpStatus.NOT_FOUND, "NOT_FOUND", "nope");
        assertError(handler.forbidden(new ForbiddenActionException("mine"), request), HttpStatus.FORBIDDEN, "FORBIDDEN", "mine");
        assertError(handler.unauthorized(new UnauthorizedException("login"), request), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "login");
        assertError(handler.accessDenied(new AccessDeniedException("x"), request), HttpStatus.FORBIDDEN, "FORBIDDEN",
                "You do not have permission to do that.");
    }

    @Test
    void badArgumentNamesTheParameter() {
        MethodArgumentTypeMismatchException ex = mock(MethodArgumentTypeMismatchException.class);
        when(ex.getName()).thenReturn("id");

        assertError(handler.badArgument(ex, request), HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Invalid value for 'id'.");
    }

    @Test
    void includesTheTraceIdWhenOneIsInTheLogContext() {
        MDC.put("traceId", "trace-123");
        try {
            ApiError body = handler.notFound(new ResourceNotFoundException("nope"), request).getBody();
            assertThat(body.traceId()).isEqualTo("trace-123");
        } finally {
            MDC.clear();
        }
    }

    private void assertError(ResponseEntity<ApiError> response, HttpStatus status, String code, String message) {
        assertThat(response.getStatusCode().value()).isEqualTo(status.value());
        ApiError body = response.getBody();
        assertThat(body.status()).isEqualTo(status.value());
        assertThat(body.code()).isEqualTo(code);
        assertThat(body.message()).isEqualTo(message);
        assertThat(body.path()).isEqualTo("/api/v1/notifications/1");
        assertThat(body.timestamp()).isNotNull();
    }
}
