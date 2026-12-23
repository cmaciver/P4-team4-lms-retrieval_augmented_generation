package com.project3.lms.review.application;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.project3.lms.review.api.ModerationRequest;
import com.project3.lms.review.api.RatingSummary;
import com.project3.lms.review.api.ReviewDetail;
import com.project3.lms.review.api.ReviewPublic;
import com.project3.lms.review.api.ReviewRequest;
import com.project3.lms.review.common.ApiException;
import com.project3.lms.review.common.PageResponse;
import com.project3.lms.review.domain.ModerationStatus;
import com.project3.lms.review.domain.Review;
import com.project3.lms.review.infrastructure.KnownFacts;
import com.project3.lms.review.infrastructure.KnownFacts.FinishedCourse;
import com.project3.lms.review.infrastructure.ReviewRepository;
import com.project3.lms.review.infrastructure.messaging.Outbox;
import com.project3.lms.review.infrastructure.messaging.Topics;
import com.project3.lms.review.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReviewService {

    record ReviewEvent(long reviewId, long enrollmentId, UUID learnerId, long courseId, int rating) {
    }

    record ModeratedEvent(long reviewId, UUID learnerId, long courseId, ModerationStatus status, String reason) {
    }

    record RatingEvent(long courseId, Double averageRating, long reviewCount) {
    }

    private static final Logger audit = LoggerFactory.getLogger("AUDIT");

    private final ReviewRepository reviews;
    private final KnownFacts facts;
    private final Outbox outbox;

    ReviewService(ReviewRepository reviews, KnownFacts facts, Outbox outbox) {
        this.reviews = reviews;
        this.facts = facts;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewPublic> ofCourse(long courseId, CurrentUser reader, int page, int size, String sort) {
        requireKnown(courseId);
        Page<Review> found = reviews.findVisible(courseId, reader.id(), PageRequest.of(page, size, readerSort(sort)));
        return PageResponse.of(found, found.map(r -> ReviewPublic.of(r, reader.id())).getContent());
    }

    @Transactional(readOnly = true)
    public RatingSummary rating(long courseId) {
        requireKnown(courseId);
        return RatingSummary.of(courseId, reviews.countByRating(courseId));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewDetail> moderationQueue(ModerationStatus status, int page, int size) {
        Set<ModerationStatus> statuses = status == null ? EnumSet.allOf(ModerationStatus.class) : EnumSet.of(status);
        Page<Review> found = reviews.findByStatusInAndDeletedAtIsNull(statuses, newestFirst(page, size));
        Map<Long, String> titles = facts.titles(found.map(Review::getCourseId).toSet());
        return PageResponse.of(found, found.map(r -> detail(r, titles)).getContent());
    }

    public ReviewDetail create(long enrollmentId, ReviewRequest request, CurrentUser learner) {
        FinishedCourse finished = facts.finishedCourse(enrollmentId)
                .filter(f -> f.learnerId().equals(learner.id()))
                .orElseThrow(() -> ApiException.forbidden("REVIEW_NOT_ALLOWED", "Finish the course before reviewing it."));
        reviews.lockCourse(finished.courseId());
        if (reviews.existsByEnrollmentIdAndDeletedAtIsNull(enrollmentId)) {
            throw ApiException.conflict("ALREADY_REVIEWED", "You already reviewed this course. Edit your review instead.");
        }
        Review review = reviews.save(new Review(enrollmentId, finished.courseId(), learner.id(), learner.name(),
                request.rating(), clean(request.comment())));
        announce(review, "ReviewCreated", event(review));
        return detail(review);
    }

    public ReviewDetail edit(long reviewId, ReviewRequest request, CurrentUser learner) {
        Review review = ownReview(reviewId, learner);
        if (review.getStatus() == ModerationStatus.REJECTED) {
            throw ApiException.conflict("REVIEW_LOCKED", "This review was rejected and is locked. Delete it and write a new one.");
        }
        boolean wasApproved = review.isApproved();
        review.edit(request.rating(), clean(request.comment()));
        announce(review, "ReviewUpdated", event(review));
        if (wasApproved) {
            announceRating(review);
        }
        return detail(review);
    }

    public void delete(long reviewId, CurrentUser user) {
        Review review = user.isAdmin() ? lockedReview(reviewId) : ownReview(reviewId, user);
        review.delete();
        announce(review, "ReviewDeleted", event(review));
        if (review.isApproved()) {
            announceRating(review);
        }
    }

    public ReviewDetail moderate(long reviewId, ModerationRequest request, CurrentUser admin) {
        Review review = lockedReview(reviewId);
        ModerationStatus before = review.getStatus();
        ModerationStatus after = request.decision().status();
        if (before != after) {
            review.moderate(after, clean(request.reason()));
            audit.info("REVIEW_{} reviewId={} by={}", after, reviewId, admin.id());
            announce(review, "ReviewModerated", new ModeratedEvent(reviewId, review.getLearnerId(), review.getCourseId(),
                    after, clean(request.reason())));
            if (before == ModerationStatus.APPROVED || after == ModerationStatus.APPROVED) {
                announceRating(review);
            }
        }
        return detail(review);
    }

    private Review ownReview(long reviewId, CurrentUser learner) {
        Review review = lockedReview(reviewId);
        if (!review.getLearnerId().equals(learner.id())) {
            throw ApiException.forbidden("NOT_YOUR_REVIEW", "You can only change your own review.");
        }
        return review;
    }

    private Review lockedReview(long reviewId) {
        Review review = reviews.findByIdAndDeletedAtIsNull(reviewId)
                .orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "There is no review " + reviewId + "."));
        reviews.lockCourse(review.getCourseId());
        return review;
    }

    private void announceRating(Review review) {
        reviews.flush(); // include this change in the count
        RatingSummary now = rating(review.getCourseId());
        announce(review, "CourseRatingChanged", new RatingEvent(now.courseId(), now.averageRating(), now.totalReviews()));
    }

    private void announce(Review review, String type, Object payload) {
        outbox.append(UUID.randomUUID(), Topics.REVIEW_EVENTS, String.valueOf(review.getCourseId()), type, payload);
    }

    private static ReviewEvent event(Review r) {
        return new ReviewEvent(r.getId(), r.getEnrollmentId(), r.getLearnerId(), r.getCourseId(), r.getRating());
    }

    private ReviewDetail detail(Review review) {
        return detail(review, facts.titles(List.of(review.getCourseId())));
    }

    private static ReviewDetail detail(Review review, Map<Long, String> titles) {
        return ReviewDetail.of(review, titles.getOrDefault(review.getCourseId(), "Course " + review.getCourseId()));
    }

    private void requireKnown(long courseId) {
        if (!facts.knowsCourse(courseId)) {
            throw ApiException.notFound("COURSE_NOT_FOUND", "Course " + courseId + " not found.");
        }
    }

    /** rating or createdAt with asc or desc */
    private static Sort readerSort(String sort) {
        Sort.Direction direction = sort.endsWith("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
        String field = sort.startsWith("rating") ? "rating" : "createdAt";
        return Sort.by(direction, field).and(Sort.by(direction, "id"));
    }

    private static Pageable newestFirst(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
