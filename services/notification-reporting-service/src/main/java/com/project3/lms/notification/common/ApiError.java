package com.project3.lms.notification.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/** Error body shared by every LMS service (see HLD/LLD 4.8). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(Instant timestamp, int status, String code, String message, String path, String traceId) {
}
