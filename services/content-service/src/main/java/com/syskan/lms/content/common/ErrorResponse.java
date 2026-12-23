package com.syskan.lms.content.common;

import java.time.Instant;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;

/** Error body, same shape as the other services so the frontend handles every error the same way. */
public record ErrorResponse(Instant timestamp, int status, String code, String message, String path,
        String traceId, List<FieldProblem> fieldErrors) {

    public record FieldProblem(String field, String message) {
    }

    public static ErrorResponse of(HttpStatusCode status, String code, String message, String path,
            List<FieldProblem> fieldErrors) {
        return new ErrorResponse(Instant.now(), status.value(), code, message, path, MDC.get("traceId"), fieldErrors);
    }
}
