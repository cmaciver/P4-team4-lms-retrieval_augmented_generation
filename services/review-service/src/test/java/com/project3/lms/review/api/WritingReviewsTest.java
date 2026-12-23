package com.project3.lms.review.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WritingReviewsTest extends ReviewTest {

    @Test
    void aLearnerWhoFinishedTheCourseCanReviewIt() throws Exception {
        others.coursePublished(courseId, "Java " + courseId);
        long enrollmentId = finishedCourse(20);

        write(enrollmentId, LEO, 5, "Loved it")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reviewId").isNumber())
                .andExpect(jsonPath("$.enrollmentId").value(enrollmentId))
                .andExpect(jsonPath("$.courseId").value(courseId))
                .andExpect(jsonPath("$.courseTitle").value("Java " + courseId))
                .andExpect(jsonPath("$.reviewerId").value(TestTokens.id(20).toString()))
                .andExpect(jsonPath("$.reviewerName").value("Leo Learner"))
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment").value("Loved it"))
                .andExpect(jsonPath("$.moderationStatus").value("PENDING"));
    }

    @Test
    void theBritishSpellingInTheDesignDocumentWorksToo() throws Exception {
        call("POST", "/api/v1/enrollments/" + finishedCourse(20) + "/reviews", LEO, body(4, "Good"))
                .andExpect(status().isCreated());
    }

    @Test
    void theCommentIsOptional() throws Exception {
        write(finishedCourse(20), LEO, 4, "  ")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.comment", nullValue()));
        call("POST", "/api/v1/enrollments/" + finishedCourse(21) + "/reviews", MIA, """
                {"rating": 3}""")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.comment", nullValue()));
    }

    @Test
    void theCourseMustBeFinishedFirst() throws Exception {
        write(999_999, LEO, 5, "Never took it")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_ALLOWED"));
    }

    @Test
    void youCannotReviewThroughSomeoneElsesEnrollment() throws Exception {
        write(finishedCourse(20), MIA, 1, "Sneaky")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_ALLOWED"));
    }

    @Test
    void thereIsOneReviewPerEnrollment() throws Exception {
        long enrollmentId = finishedCourse(20);
        write(enrollmentId, LEO, 5, "First");

        write(enrollmentId, LEO, 1, "Second")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_REVIEWED"));
    }

    @Test
    void doubleClickingSubmitStillMakesOneReview() throws Exception {
        long enrollmentId = finishedCourse(20);
        Callable<Integer> click = () -> write(enrollmentId, LEO, 5, "Once").andReturn().getResponse().getStatus();

        try (var pool = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> results = pool.invokeAll(List.of(click, click, click, click));
            assertThat(results).extracting(Future::resultNow).containsExactlyInAnyOrder(201, 409, 409, 409);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"rating\": 0}", "{\"rating\": 6}", "{\"comment\": \"no stars\"}"})
    void theRatingMustBeOneToFive(String json) throws Exception {
        call("POST", "/api/v1/enrollments/" + finishedCourse(20) + "/reviews", LEO, json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("rating"));
    }

    @Test
    void theCommentCannotBeTooLong() throws Exception {
        write(finishedCourse(20), LEO, 5, "x".repeat(2001))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("comment"));
    }

    @Test
    void anEditedReviewWaitsForApprovalAgain() throws Exception {
        int id = approvedReview(20, 2);

        call("PUT", "/api/v1/reviews/" + id, LEO, body(4, "Grew on me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.comment").value("Grew on me"))
                .andExpect(jsonPath("$.moderationStatus").value("PENDING"));
        courseReviews(MIA).andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void aRejectedReviewIsLockedAndMustBeDeletedAndRewritten() throws Exception {
        int id = review(20, 1);
        moderate(id, "REJECTED");

        call("PUT", "/api/v1/reviews/" + id, LEO, body(2, "Softer"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REVIEW_LOCKED"));
        call("DELETE", "/api/v1/reviews/" + id, LEO, null).andExpect(status().isNoContent());
    }

    @Test
    void aReviewStillWaitingCanBeEdited() throws Exception {
        int id = review(20, 2);

        call("PUT", "/api/v1/reviews/" + id, LEO, body(3, "Typo fixed")).andExpect(status().isOk());

        courseReviews(LEO).andExpect(jsonPath("$.content[*].rating", contains(3)));
    }

    @Test
    void theEmailIsShownWhenTheTokenHasNoName() throws Exception {
        write(finishedCourse(20), TestTokens.withoutName(20, "LEARNER"), 5, "Hi")
                .andExpect(jsonPath("$.reviewerName").value("user20@lms.test"));
    }

    @Test
    void onlyTheAuthorCanEditOrDeleteAReview() throws Exception {
        int id = review(20, 5);

        call("PUT", "/api/v1/reviews/" + id, MIA, body(1, "Hacked"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_YOUR_REVIEW"));
        call("DELETE", "/api/v1/reviews/" + id, MIA, null).andExpect(status().isForbidden());
    }

    @Test
    void aDeletedReviewIsGoneAndCanBeWrittenAgain() throws Exception {
        long enrollmentId = finishedCourse(20);
        int id = read(write(enrollmentId, LEO, 5, "First try"), "$.reviewId");

        call("DELETE", "/api/v1/reviews/" + id, LEO, null).andExpect(status().isNoContent());

        courseReviews(LEO).andExpect(jsonPath("$.content", hasSize(0)));
        call("DELETE", "/api/v1/reviews/" + id, LEO, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_FOUND"));
        write(enrollmentId, LEO, 4, "Second try").andExpect(status().isCreated());
        courseReviews(LEO).andExpect(jsonPath("$.content[*].comment", contains("Second try")));
    }
}
