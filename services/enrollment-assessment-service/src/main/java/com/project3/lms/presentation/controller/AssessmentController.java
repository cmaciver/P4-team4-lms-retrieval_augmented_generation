package com.project3.lms.presentation.controller;

import com.project3.lms.application.dto.request.AiDraftRequest;
import com.project3.lms.application.service.QuizDraftService;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestHeader;
import com.project3.lms.application.dto.request.AssessmentRequest;
import com.project3.lms.application.dto.request.AssessmentStatusUpdateRequest;
import com.project3.lms.application.dto.request.AttemptLimitRequest;
import com.project3.lms.application.dto.response.AssessmentDetail;
import com.project3.lms.application.dto.response.AssessmentSummary;
import com.project3.lms.application.service.AssessmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Same paths and bodies as P2, so the frontend keeps working. */
@RestController
@RequestMapping("/api/v1")
public class AssessmentController {

    private static final String TRAINER_OR_ADMIN = "hasAnyRole('TRAINER', 'ADMIN')";

    private final AssessmentService assessmentService;
    private final QuizDraftService quizDraftService;

    public AssessmentController(AssessmentService assessmentService, QuizDraftService quizDraftService) {
        this.assessmentService = assessmentService;
        this.quizDraftService = quizDraftService;
    }

    /** Creates an assessment (201), or replaces one when assessmentId is sent (200). */
    @PostMapping("/courses/{courseId}/assessments")
    @PreAuthorize(TRAINER_OR_ADMIN)
    public ResponseEntity<AssessmentDetail> save(
            @PathVariable Long courseId,
            @Valid @RequestBody AssessmentRequest request
    ) {
        AssessmentDetail saved = assessmentService.save(courseId, request);
        return ResponseEntity
                .status(request.assessmentId() == null ? HttpStatus.CREATED : HttpStatus.OK)
                .body(saved);
    }

    @GetMapping("/courses/{courseId}/assessments")
    public List<AssessmentSummary> list(@PathVariable Long courseId) {
        return assessmentService.listForCourse(courseId);
    }

    @GetMapping("/assessments/{assessmentId}")
    public AssessmentDetail get(@PathVariable Long assessmentId) {
        return assessmentService.get(assessmentId);
    }

    @PatchMapping("/assessments/{assessmentId}/attempt-limit")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setAttemptLimit(
            @PathVariable Long assessmentId,
            @Valid @RequestBody AttemptLimitRequest request
    ) {
        assessmentService.setAttemptLimit(assessmentId, request.maxAttempts());
    }

    @PatchMapping("/assessments/{assessmentId}/status")
    @PreAuthorize(TRAINER_OR_ADMIN)
    public AssessmentDetail updateStatus(
            @PathVariable Long assessmentId,
            @Valid @RequestBody AssessmentStatusUpdateRequest request
    ) {
        return assessmentService.updateStatus(assessmentId, request.status());
    }

    @PostMapping("/assessments/{assessmentId}/questions/ai-draft")
    @PreAuthorize(TRAINER_OR_ADMIN)
    public AssessmentDetail draftQuestions(
            @PathVariable Long assessmentId,
            @Valid @RequestBody AiDraftRequest request,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        return quizDraftService.draft(assessmentId, request, authorization);
    }
}
