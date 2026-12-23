package com.project3.lms.identity.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

@Getter @Builder
public class ApiError {
    private Instant timestamp;
    private int status;
    private String error;
    private String message;
    private String path;
    private List<FieldMessage> fieldErrors;

    /** The shape the frontend reads: [{ "field": "email", "message": "..." }] */
    public record FieldMessage(String field, String message) {
    }
}