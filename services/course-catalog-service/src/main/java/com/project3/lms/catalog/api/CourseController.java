package com.project3.lms.catalog.api;

import java.util.List;

import com.project3.lms.catalog.application.CourseService;
import com.project3.lms.catalog.application.DescriptionDrafts;
import com.project3.lms.catalog.common.PageResponse;
import com.project3.lms.catalog.domain.CourseStatus;
import com.project3.lms.catalog.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class CourseController {

    private static final String TRAINER_OR_ADMIN = "hasAnyRole('TRAINER', 'ADMIN')";

    private final CourseService courses;
    private final DescriptionDrafts drafts;

    CourseController(CourseService courses, DescriptionDrafts drafts) {
        this.courses = courses;
        this.drafts = drafts;
    }

    @GetMapping("/courses")
    PageResponse<CourseSummary> search(@RequestParam(defaultValue = "") String q,
                                       @RequestParam(defaultValue = "") String category,
                                       @RequestParam(defaultValue = "0") @Min(0) int page,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                       @RequestParam(defaultValue = "title,asc") String sort) {
        return courses.searchPublished(q, category, page, size, sort);
    }

    @GetMapping("/courses/categories")
    List<String> categories() {
        return courses.categoryNames();
    }

    @GetMapping("/courses/mine")
    @PreAuthorize(TRAINER_OR_ADMIN)
    PageResponse<CourseSummary> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
                                     @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size,
                                     @RequestParam(defaultValue = "updatedAt,desc") String sort,
                                     @AuthenticationPrincipal Jwt jwt) {
        return courses.taughtBy(CurrentUser.from(jwt), page, size, sort);
    }

    @GetMapping("/admin/courses")
    @PreAuthorize("hasRole('ADMIN')")
    PageResponse<CourseSummary> all(@RequestParam(required = false) CourseStatus status,
                                    @RequestParam(defaultValue = "0") @Min(0) int page,
                                    @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size,
                                    @RequestParam(defaultValue = "updatedAt,desc") String sort) {
        return courses.all(status, page, size, sort);
    }

    @GetMapping("/courses/{courseId}")
    CourseDetail detail(@PathVariable long courseId, @AuthenticationPrincipal Jwt jwt) {
        return courses.detail(courseId, CurrentUser.from(jwt));
    }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(TRAINER_OR_ADMIN)
    CourseDetail create(@Valid @RequestBody CourseRequest request, @AuthenticationPrincipal Jwt jwt) {
        return courses.create(request, CurrentUser.from(jwt));
    }

    @PutMapping("/courses/{courseId}")
    @PreAuthorize(TRAINER_OR_ADMIN)
    CourseDetail update(@PathVariable long courseId, @Valid @RequestBody CourseUpdateRequest request,
                        @AuthenticationPrincipal Jwt jwt) {
        return courses.update(courseId, request, CurrentUser.from(jwt));
    }

    @PatchMapping("/courses/{courseId}/publish")
    @PreAuthorize(TRAINER_OR_ADMIN)
    CourseDetail publish(@PathVariable long courseId, @AuthenticationPrincipal Jwt jwt) {
        return courses.publish(courseId, CurrentUser.from(jwt));
    }

    @PatchMapping("/courses/{courseId}/archive")
    @PreAuthorize(TRAINER_OR_ADMIN)
    CourseDetail archive(@PathVariable long courseId, @AuthenticationPrincipal Jwt jwt) {
        return courses.archive(courseId, CurrentUser.from(jwt));
    }

    /** Trainer reviews the draft before saving. */
    @PostMapping("/courses/{courseId}/description/ai-draft")
    @PreAuthorize(TRAINER_OR_ADMIN)
    DescriptionDraft draftDescription(@PathVariable long courseId, @Valid @RequestBody(required = false) DraftRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        return drafts.draft(courseId, request == null ? null : request.notes(), CurrentUser.from(jwt));
    }
}
