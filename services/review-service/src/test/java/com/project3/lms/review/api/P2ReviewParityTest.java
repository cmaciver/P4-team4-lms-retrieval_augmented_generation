package com.project3.lms.review.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P2 ReviewApiTest cases against this service. */
class P2ReviewParityTest extends ReviewTest {

    private static final String TRAINER = TestTokens.trainer(10);

    private long miaDone;
    private int approved;

    @BeforeEach
    void p2Data() throws Exception {
        others.coursePublished(courseId, "Java 101");
        miaDone = finishedCourse(21);
        approved = read(write(miaDone, MIA, 5, "Great"), "$.reviewId");
        moderate(approved, "APPROVED");
    }

    // ---------- writing ----------

    @Test
    void aNewReviewWaitsForModeration() throws Exception {
        write(finishedCourse(20), LEO, 4, "  Solid course  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.comment").value("Solid course"))
                .andExpect(jsonPath("$.moderationStatus").value("PENDING"))
                .andExpect(jsonPath("$.courseTitle").value("Java 101"));
    }

    @Test
    void createRules() throws Exception {
        call("POST", "/api/v1/enrollments/" + (miaDone + 500) + "/reviews", LEO, "{\"rating\":4}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Finish the course before reviewing it."));
        call("POST", "/api/v1/enrollments/" + miaDone + "/reviews", LEO, "{\"rating\":4}").andExpect(status().isForbidden());
        call("POST", "/api/v1/enrollments/" + miaDone + "/reviews", MIA, "{\"rating\":4}").andExpect(status().isConflict());
        call("POST", "/api/v1/enrollments/" + miaDone + "/reviews", TRAINER, "{\"rating\":4}").andExpect(status().isForbidden());
        call("POST", "/api/v1/enrollments/" + miaDone + "/reviews", MIA, "{\"rating\":9}").andExpect(status().isBadRequest());
    }

    @Test
    void anEditGoesBackToPendingAndARejectedReviewIsLocked() throws Exception {
        call("PUT", "/api/v1/reviews/" + approved, MIA, "{\"rating\":3,\"comment\":\" \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(3))
                .andExpect(jsonPath("$.comment").doesNotExist())
                .andExpect(jsonPath("$.moderationStatus").value("PENDING"));
        call("PUT", "/api/v1/reviews/" + approved, LEO, "{\"rating\":1}").andExpect(status().isForbidden());
        call("PUT", "/api/v1/reviews/999999", MIA, "{\"rating\":1}").andExpect(status().isNotFound());
        moderate(approved, "REJECTED").andExpect(status().isOk());
        call("PUT", "/api/v1/reviews/" + approved, MIA, "{\"rating\":2}").andExpect(status().isConflict());
    }

    @Test
    void theOwnerCanDelete() throws Exception {
        call("DELETE", "/api/v1/reviews/" + approved, LEO, null).andExpect(status().isForbidden());
        call("DELETE", "/api/v1/reviews/" + approved, MIA, null).andExpect(status().isNoContent());
        call("DELETE", "/api/v1/reviews/" + approved, ADMIN, null).andExpect(status().isNotFound());
        call("DELETE", "/api/v1/reviews/" + approved, null, null).andExpect(status().isUnauthorized());
    }

    @Test
    void anAdminCanDeleteAnyReview() throws Exception {
        call("DELETE", "/api/v1/reviews/" + approved, ADMIN, null).andExpect(status().isNoContent());

        courseReviews(null).andExpect(jsonPath("$.content", hasSize(0)));
    }

    // ---------- reading ----------

    @Test
    void thePublicSeesApprovedReviewsAndTheAuthorAlsoSeesTheirOwn() throws Exception {
        write(finishedCourse(20), LEO, 2, "Meh").andExpect(status().isCreated());

        courseReviews(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].reviewerName", contains("Mia Learner")))
                .andExpect(jsonPath("$.content[0].mine").value(false));
        get("/api/v1/courses/" + courseId + "/reviews?sort=rating,asc", LEO)
                .andExpect(jsonPath("$.content[*].rating", contains(2, 5)))
                .andExpect(jsonPath("$.content[0].mine").value(true))
                .andExpect(jsonPath("$.content[0].moderationStatus").value("PENDING"));
        get("/api/v1/courses/" + courseId + "/reviews?sort=rating", LEO)
                .andExpect(jsonPath("$.content[*].rating", contains(5, 2)));
        get("/api/v1/courses/" + courseId + "/reviews?sort=createdAt,asc", LEO)
                .andExpect(jsonPath("$.content[*].rating", contains(5, 2)));
        get("/api/v1/courses/999999/reviews", null).andExpect(status().isNotFound());
    }

    @Test
    void theRatingSummaryCountsApprovedReviewsOnly() throws Exception {
        get("/api/v1/courses/" + courseId + "/rating-summary", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.averageRating").value(5.0))
                .andExpect(jsonPath("$.totalReviews").value(1))
                .andExpect(jsonPath("$.distribution.5").value(1))
                .andExpect(jsonPath("$.distribution.1").value(0));
        get("/api/v1/courses/999999/rating-summary", null).andExpect(status().isNotFound());
    }

    @Test
    void theAverageHasOneDecimal() throws Exception {
        approvedReview(22, 4);
        approvedReview(23, 4);

        get("/api/v1/courses/" + courseId + "/rating-summary", null).andExpect(jsonPath("$.averageRating").value(4.3));
    }

    // ---------- moderation ----------

    @Test
    void theModerationQueueIsForAdminsAndFiltersByStatus() throws Exception {
        write(finishedCourse(20), LEO, 4, "ok");

        get("/api/v1/admin/reviews", ADMIN).andExpect(jsonPath("$.totalElements").value(2));
        get("/api/v1/admin/reviews?moderationStatus=PENDING", ADMIN)
                .andExpect(jsonPath("$.content[*].reviewerName", contains("Leo Learner")));
        get("/api/v1/admin/reviews", LEO).andExpect(status().isForbidden());
    }

    @Test
    void anAdminApprovesOrRejects() throws Exception {
        int id = read(write(finishedCourse(20), LEO, 4, "ok"), "$.reviewId");

        moderate(id, "APPROVED").andExpect(status().isOk()).andExpect(jsonPath("$.moderationStatus").value("APPROVED"));
        call("PATCH", "/api/v1/admin/reviews/" + id + "/moderation", ADMIN, """
                {"decision":"REJECTED","reason":"Off topic"}""")
                .andExpect(jsonPath("$.moderationStatus").value("REJECTED"));
    }

    @Test
    void moderationRules() throws Exception {
        moderate(approved, "PENDING").andExpect(status().isBadRequest());
        call("PATCH", "/api/v1/admin/reviews/" + approved + "/moderation", ADMIN, "{}").andExpect(status().isBadRequest());
        moderate(999999, "APPROVED").andExpect(status().isNotFound());
        call("PATCH", "/api/v1/admin/reviews/" + approved + "/moderation", TRAINER, """
                {"decision":"APPROVED"}""").andExpect(status().isForbidden());
    }
}
