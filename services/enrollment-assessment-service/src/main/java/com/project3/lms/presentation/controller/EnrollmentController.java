

package com.project3.lms.presentation.controller;

import com.project3.lms.application.dto.response.CourseLearner;
import com.project3.lms.application.dto.response.EnrollmentSummary;
import com.project3.lms.application.dto.response.PageResponse;
import com.project3.lms.domain.EnrollmentStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.UUID;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project3.lms.application.dto.response.EnrollmentResponse;
import com.project3.lms.application.mapper.EnrollmentMapper;
import com.project3.lms.application.service.EnrollmentService;
import com.project3.lms.security.AuthenticatedUser;

@RestController
@RequestMapping("/api/v1")
@Validated
public class EnrollmentController {

    private final EnrollmentService enrollmentService;
    private final EnrollmentMapper enrollmentMapper;
    private final AuthenticatedUser authenticatedUser;

    public EnrollmentController(
            EnrollmentService enrollmentService,
            EnrollmentMapper enrollmentMapper,
            AuthenticatedUser authenticatedUser
    ) {
        this.enrollmentService = enrollmentService;
        this.enrollmentMapper = enrollmentMapper;
        this.authenticatedUser = authenticatedUser;
    }

    @PostMapping("/courses/{courseId}/enrollments")
    @PreAuthorize("hasRole('LEARNER')")
    public ResponseEntity<EnrollmentResponse> createEnrollment(
            @PathVariable Long courseId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = authenticatedUser.getUserId(jwt);

        var enrollment = enrollmentService.enroll(userId, courseId);

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(enrollmentMapper.toResponse(enrollment));
    }

    @GetMapping("/enrollments")
    public PageResponse<EnrollmentSummary> myEnrollments(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return enrollmentService.myEnrollments(
                authenticatedUser.getUserId(jwt), status, page, size);
    }

    /** For the course's trainer or an admin. */
    @GetMapping("/courses/{courseId}/enrollments")
    @PreAuthorize("hasAnyRole('TRAINER', 'ADMIN')")
    public List<CourseLearner> courseLearners(@PathVariable Long courseId) {
        return enrollmentService.courseLearners(courseId);
    }

    @GetMapping("/enrollments/{enrollmentId}")
    public ResponseEntity<EnrollmentResponse> getEnrollment(
            @PathVariable Long enrollmentId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = authenticatedUser.getUserId(jwt);

        var enrollment = enrollmentService.getEnrollmentForUser(
                enrollmentId,
                userId
        );

        return ResponseEntity.ok(
                enrollmentMapper.toResponse(enrollment)
        );
    }
}

