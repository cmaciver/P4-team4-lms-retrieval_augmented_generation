package com.project3.lms.review.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReadingAndModeratingTest extends ReviewTest {

    @Test
    void aReviewIsPrivateToItsAuthorUntilApproved() throws Exception {
        int id = review(20, 5);

        courseReviews(MIA).andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
        courseReviews(LEO)
                .andExpect(jsonPath("$.content[0].reviewId").value(id))
                .andExpect(jsonPath("$.content[0].mine").value(true))
                .andExpect(jsonPath("$.content[0].moderationStatus").value("PENDING"));

        moderate(id, "APPROVED")
                .andExpect(status().isOk()).andExpect(jsonPath("$.moderationStatus").value("APPROVED"));

        courseReviews(MIA)
                .andExpect(jsonPath("$.content[0].reviewerName").value("Learner 20"))
                .andExpect(jsonPath("$.content[0].comment").value("Rated 5"))
                .andExpect(jsonPath("$.content[0].mine").value(false));
    }

    @Test
    void theNewestReviewsComeFirstAndArePaged() throws Exception {
        int first = approvedReview(30, 3);
        int second = approvedReview(31, 4);

        courseReviews(LEO).andExpect(jsonPath("$.content[*].reviewId", contains(second, first)));
        get("/api/v1/courses/" + courseId + "/reviews?size=1&page=1", LEO)
                .andExpect(jsonPath("$.content[*].reviewId", contains(first)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        get("/api/v1/courses/" + courseId + "/reviews?size=500", LEO).andExpect(status().isBadRequest());
    }

    @Test
    void onlyApprovedReviewsCountTowardsTheRating() throws Exception {
        approvedReview(30, 5);
        approvedReview(31, 4);
        approvedReview(32, 4);
        review(33, 1);
        moderate(review(34, 1), "REJECTED");

        ratingSummary()
                .andExpect(jsonPath("$.courseId").value(courseId))
                .andExpect(jsonPath("$.averageRating").value(4.3))
                .andExpect(jsonPath("$.totalReviews").value(3))
                .andExpect(jsonPath("$.distribution['5']").value(1))
                .andExpect(jsonPath("$.distribution['4']").value(2))
                .andExpect(jsonPath("$.distribution['1']").value(0));
    }

    @Test
    void aCourseWithNoReviewsHasNoAverage() throws Exception {
        others.coursePublished(courseId, "Empty " + courseId);
        ratingSummary()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.averageRating", nullValue()))
                .andExpect(jsonPath("$.totalReviews").value(0));
        get("/api/v1/courses/" + courseId + "/rating", LEO).andExpect(status().isOk());
    }

    @Test
    void anApprovedReviewCanBeTakenDownLater() throws Exception {
        int id = approvedReview(20, 5);

        call("PATCH", "/api/v1/admin/reviews/" + id + "/moderation", ADMIN, """
                {"decision": "REJECTED", "reason": "Spam"}""").andExpect(status().isOk());

        courseReviews(MIA).andExpect(jsonPath("$.content", hasSize(0)));
        ratingSummary().andExpect(jsonPath("$.totalReviews").value(0));
    }

    @Test
    void theModerationQueueCanBeFilteredByStatus() throws Exception {
        int pending = review(30, 5);
        int approved = approvedReview(31, 5);

        get("/api/v1/admin/reviews", ADMIN)
                .andExpect(jsonPath("$.content[*].reviewId", containsInAnyOrder(pending, approved)))
                .andExpect(jsonPath("$.content[0].courseTitle").value("Course " + courseId));
        get("/api/v1/admin/reviews?moderationStatus=PENDING", ADMIN)
                .andExpect(jsonPath("$.content[*].reviewId", contains(pending)));
    }

    @Test
    void theDecisionMustBeApprovedOrRejected() throws Exception {
        int id = review(20, 5);

        moderate(id, "PENDING").andExpect(status().isBadRequest());
        call("PATCH", "/api/v1/admin/reviews/" + id + "/moderation", ADMIN, "{}").andExpect(status().isBadRequest());
        moderate(987_654, "APPROVED").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /api/v1/courses/1/reviews, TRAINER, 200",
            "GET, /api/v1/courses/1/rating-summary, TRAINER, 200",
            "POST, /api/v1/enrollments/1/reviews, TRAINER, 403",
            "POST, /api/v1/enrollments/1/reviews, ADMIN, 403",
            "PUT, /api/v1/reviews/1, TRAINER, 403",
            "DELETE, /api/v1/reviews/1, TRAINER, 403",
            "GET, /api/v1/admin/reviews, ADMIN, 200",
            "GET, /api/v1/admin/reviews, TRAINER, 403",
            "GET, /api/v1/admin/reviews, LEARNER, 403",
            "PATCH, /api/v1/admin/reviews/1/moderation, LEARNER, 403",
            "PATCH, /api/v1/admin/reviews/1/moderation, TRAINER, 403",
            "GET, /api/v1/courses/1/reviews, , 200",
            "GET, /api/v1/courses/1/rating-summary, , 200",
            "DELETE, /api/v1/reviews/1, , 401",
            "POST, /api/v1/enrollments/1/reviews, , 401",
            "GET, /api/v1/admin/reviews, , 401",
    })
    void eachRoleCanOnlyDoWhatTheRbacMatrixAllows(String method, String path, String role, int expected) throws Exception {
        jdbc.update("insert ignore into course_title (course_id, title) values (1, 'Java Basics')");
        String token = role == null ? null : TestTokens.token(5, "Someone", role);
        String json = switch (method) {
            case "POST", "PUT" -> body(5, "x");
            case "PATCH" -> "{\"decision\": \"APPROVED\"}";
            default -> null;
        };
        call(method, path, token, json).andExpect(status().is(expected));
    }
}
