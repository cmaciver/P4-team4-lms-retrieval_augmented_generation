package com.project3.lms.presentation.controller;

import com.project3.lms.application.dto.request.AttemptRequest;
import com.project3.lms.application.dto.response.AttemptDetail;
import com.project3.lms.application.dto.response.AttemptResult;
import com.project3.lms.application.dto.response.AttemptSummary;
import com.project3.lms.application.service.AttemptService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AttemptController {

    private final AttemptService attemptService;

    public AttemptController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    /** Graded immediately. */
    @PostMapping("/assessments/{assessmentId}/attempts")
    @PreAuthorize("hasRole('LEARNER')")
    @ResponseStatus(HttpStatus.CREATED)
    public AttemptResult submit(
            @PathVariable Long assessmentId,
            @Valid @RequestBody AttemptRequest request
    ) {
        return attemptService.submit(assessmentId, request);
    }

    @GetMapping("/assessments/{assessmentId}/attempts")
    public List<AttemptSummary> history(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) UUID learnerId
    ) {
        return attemptService.history(assessmentId, learnerId);
    }

    @GetMapping("/attempts/{attemptId}")
    public AttemptDetail get(@PathVariable Long attemptId) {
        return attemptService.get(attemptId);
    }
}
