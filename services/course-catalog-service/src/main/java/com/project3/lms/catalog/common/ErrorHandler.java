package com.project3.lms.catalog.common;

import java.util.List;

import com.project3.lms.catalog.common.ErrorResponse.FieldProblem;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(ApiException e, HttpServletRequest request) {
        return respond(e.getStatus(), e.getCode(), e.getMessage(), request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(MethodArgumentNotValidException e, HttpServletRequest request) {
        List<FieldProblem> problems = e.getFieldErrors().stream()
                .map(f -> new FieldProblem(f.getField(), f.getDefaultMessage()))
                .toList();
        return respond(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Some fields need fixing.", request, problems);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(HandlerMethodValidationException e, HttpServletRequest request) {
        List<FieldProblem> problems = e.getParameterValidationResults().stream()
                .flatMap(p -> p.getResolvableErrors().stream()
                        .map(error -> new FieldProblem(p.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        return respond(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Some values aren't allowed.", request, problems);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "'" + e.getName() + "' has an invalid value.", request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(HttpMessageNotReadableException e, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "The request body isn't valid JSON.", request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(AccessDeniedException e, HttpServletRequest request) {
        if (request.getUserPrincipal() == null) {
            return respond(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Log in first.", request, null);
        }
        return respond(HttpStatus.FORBIDDEN, "FORBIDDEN", "Your role can't do this.", request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(OptimisticLockingFailureException e, HttpServletRequest request) {
        return respond(HttpStatus.CONFLICT, "CHANGED_BY_SOMEONE_ELSE", "Someone else just changed this. Reload and try again.", request, null);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> handle(Exception e, HttpServletRequest request) {
        // Spring errors keep their own status
        if (e instanceof org.springframework.web.ErrorResponse known) {
            HttpStatus status = HttpStatus.valueOf(known.getStatusCode().value());
            return respond(status, status.name(), status.getReasonPhrase(), request, null);
        }
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong on our side.", request, null);
    }

    private static ResponseEntity<ErrorResponse> respond(HttpStatus status, String code, String message,
                                                         HttpServletRequest request, List<FieldProblem> problems) {
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status, code, message, request.getRequestURI(), problems));
    }
}
