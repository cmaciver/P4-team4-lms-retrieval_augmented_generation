package com.project3.lms.review.api;

import java.util.concurrent.atomic.AtomicLong;

import com.project3.lms.review.ServiceTest;
import com.project3.lms.review.TestTokens;
import com.project3.lms.review.infrastructure.messaging.OtherServices;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.ResultActions;

public abstract class ReviewTest extends ServiceTest {

    private static final AtomicLong IDS = new AtomicLong(1000);

    protected static final String ADMIN = TestTokens.admin(1);
    protected static final String LEO = TestTokens.learner(20);
    protected static final String MIA = TestTokens.token(21, "Mia Learner", "LEARNER");

    @Autowired
    protected KafkaTemplate<String, String> kafka;

    protected OtherServices others;
    protected long courseId;

    @BeforeEach
    void newCourse() {
        others = new OtherServices(kafka, jdbc);
        courseId = IDS.incrementAndGet();
    }

    protected long finishedCourse(long learnerId) {
        long enrollmentId = IDS.incrementAndGet();
        others.learnerFinishedCourse(enrollmentId, learnerId, courseId);
        return enrollmentId;
    }

    protected ResultActions write(long enrollmentId, String token, int rating, String comment) throws Exception {
        return call("POST", "/api/v1/enrollments/" + enrollmentId + "/reviews", token, body(rating, comment));
    }

    protected int review(long learnerId, int rating) throws Exception {
        String token = TestTokens.token(learnerId, "Learner " + learnerId, "LEARNER");
        return read(write(finishedCourse(learnerId), token, rating, "Rated " + rating), "$.reviewId");
    }

    protected int approvedReview(long learnerId, int rating) throws Exception {
        int id = review(learnerId, rating);
        moderate(id, "APPROVED");
        return id;
    }

    protected ResultActions moderate(int reviewId, String decision) throws Exception {
        return call("PATCH", "/api/v1/admin/reviews/" + reviewId + "/moderation", ADMIN, """
                {"decision": "%s"}""".formatted(decision));
    }

    protected ResultActions courseReviews(String token) throws Exception {
        return get("/api/v1/courses/" + courseId + "/reviews", token);
    }

    protected ResultActions ratingSummary() throws Exception {
        return get("/api/v1/courses/" + courseId + "/rating-summary", LEO);
    }

    protected static String body(int rating, String comment) {
        return """
                {"rating": %d, "comment": "%s"}""".formatted(rating, comment);
    }
}
