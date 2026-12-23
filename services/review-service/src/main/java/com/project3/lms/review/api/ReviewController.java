package com.project3.lms.review.api;

import com.project3.lms.review.application.ReviewService;
import com.project3.lms.review.common.PageResponse;
import com.project3.lms.review.domain.ModerationStatus;
import com.project3.lms.review.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
class ReviewController {

    private static final String LEARNER = "hasRole('LEARNER')";
    private static final String ADMIN = "hasRole('ADMIN')";

    private final ReviewService reviews;

    ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/courses/{courseId}/reviews")
    PageResponse<ReviewPublic> ofCourse(@PathVariable long courseId,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                        @RequestParam(defaultValue = "createdAt,desc") String sort,
                                        @AuthenticationPrincipal Jwt jwt) {
        return reviews.ofCourse(courseId, CurrentUser.from(jwt), page, size, sort);
    }

    @GetMapping({"/courses/{courseId}/rating-summary", "/courses/{courseId}/rating"})
    RatingSummary rating(@PathVariable long courseId) {
        return reviews.rating(courseId);
    }

    @PostMapping({"/enrollments/{enrollmentId}/reviews", "/enrolments/{enrollmentId}/reviews"})
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(LEARNER)
    ReviewDetail create(@PathVariable long enrollmentId, @Valid @RequestBody ReviewRequest request,
                        @AuthenticationPrincipal Jwt jwt) {
        return reviews.create(enrollmentId, request, CurrentUser.from(jwt));
    }

    @PutMapping("/reviews/{reviewId}")
    @PreAuthorize(LEARNER)
    ReviewDetail edit(@PathVariable long reviewId, @Valid @RequestBody ReviewRequest request,
                      @AuthenticationPrincipal Jwt jwt) {
        return reviews.edit(reviewId, request, CurrentUser.from(jwt));
    }

    @DeleteMapping("/reviews/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('LEARNER', 'ADMIN')")
    void delete(@PathVariable long reviewId, @AuthenticationPrincipal Jwt jwt) {
        reviews.delete(reviewId, CurrentUser.from(jwt));
    }

    @GetMapping("/admin/reviews")
    @PreAuthorize(ADMIN)
    PageResponse<ReviewDetail> moderationQueue(@RequestParam(required = false) ModerationStatus moderationStatus,
                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return reviews.moderationQueue(moderationStatus, page, size);
    }

    @PatchMapping("/admin/reviews/{reviewId}/moderation")
    @PreAuthorize(ADMIN)
    ReviewDetail moderate(@PathVariable long reviewId, @Valid @RequestBody ModerationRequest request,
                          @AuthenticationPrincipal Jwt jwt) {
        return reviews.moderate(reviewId, request, CurrentUser.from(jwt));
    }
}
