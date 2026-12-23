package com.project3.lms.catalog.common;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatusCode;

public record ErrorResponse(Instant timestamp, int status, String code, String message, String path,
                            String traceId, List<FieldProblem> fieldErrors) {

    public record FieldProblem(String field, String message) {
    }

    public static ErrorResponse of(HttpStatusCode status, String code, String message, String path,
                                   List<FieldProblem> fieldErrors) {
        return new ErrorResponse(Instant.now(), status.value(), code, message, path, Trace.current(), fieldErrors);
    }
}
