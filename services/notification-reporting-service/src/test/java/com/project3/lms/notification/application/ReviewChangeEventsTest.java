package com.project3.lms.notification.application;

import com.project3.lms.notification.common.InvalidEventException;
import com.project3.lms.notification.domain.NotificationType;
import com.project3.lms.notification.domain.ReviewProjection;
import com.project3.lms.notification.infrastructure.persistence.AttemptProjectionRepository;
import com.project3.lms.notification.infrastructure.persistence.CourseProjectionRepository;
import com.project3.lms.notification.infrastructure.persistence.EnrolmentProjectionRepository;
import com.project3.lms.notification.infrastructure.persistence.ProcessedEventRepository;
import com.project3.lms.notification.infrastructure.persistence.ReviewProjectionRepository;
import com.project3.lms.notification.infrastructure.persistence.UserProjectionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewChangeEventsTest {

    @Mock ProcessedEventRepository processed;
    @Mock NotificationService notifications;
    @Mock UserProjectionRepository users;
    @Mock CourseProjectionRepository courses;
    @Mock EnrolmentProjectionRepository enrolments;
    @Mock ReviewProjectionRepository reviews;
    @Mock AttemptProjectionRepository attempts;
    @InjectMocks NotificationEventProcessor processor;

    private ReviewProjection approved() {
        ReviewProjection review = new ReviewProjection();
        review.setReviewId("r1");
        review.setCourseId("c1");
        review.setRating(4);
        review.setModerationStatus("APPROVED");
        when(reviews.findById("r1")).thenReturn(Optional.of(review));
        return review;
    }

    @Test
    void anEditedReviewGoesBackToModeration() {
        ReviewProjection review = approved();

        processor.process(new EventEnvelope("evt-1", "ReviewUpdated", Map.of("reviewId", "r1", "rating", 2)));

        assertThat(review.getRating()).isEqualTo(2);
        assertThat(review.getModerationStatus()).isEqualTo("PENDING");
        verify(notifications).notifyAdmins(NotificationType.REVIEW_SUBMITTED, "Review updated",
                "An updated review is waiting for moderation.", "REVIEW", "r1", "evt-1");
    }

    @Test
    void anEditWithoutARatingKeepsTheOldOne() {
        ReviewProjection review = approved();

        processor.process(new EventEnvelope("evt-2", "ReviewUpdated", Map.of("reviewId", "r1")));

        assertThat(review.getRating()).isEqualTo(4);
    }

    @Test
    void anEditToAnUnknownReviewIsInvalid() {
        assertThatThrownBy(() -> processor.process(
                new EventEnvelope("evt-3", "ReviewUpdated", Map.of("reviewId", "r9"))))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void aDeletedReviewLeavesTheReport() {
        processor.process(new EventEnvelope("evt-4", "ReviewDeleted", Map.of("reviewId", "r1")));

        verify(reviews).deleteById("r1");
    }
}
