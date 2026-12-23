package com.project3.lms.catalog.infrastructure.messaging;

import static java.time.temporal.ChronoUnit.HOURS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.awaitility.core.ThrowingRunnable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

/** Local copies of M4 and M5 data. */
class CourseNumbersTest extends ServiceTest {

    private static final String ENROLLMENTS = "enrollment.events";
    private static final String REVIEWS = "review.events";
    private static final String TINA = TestTokens.trainer(10);

    @Autowired
    KafkaTemplate<String, String> kafka;

    long courseId;

    @BeforeEach
    void aPublishedCourse() throws Exception {
        courseId = publishedCourse(TINA, "Java", "Programming");
    }

    @Test
    void aConfirmedEnrollmentShowsUpForTheLearnerAndInTheCount() throws Exception {
        enrollment("EnrollmentConfirmed", 701, 20);
        enrollment("EnrollmentConfirmed", 702, 21);

        eventually(() -> assertThat(detail(20, "$.enrollmentCount")).isEqualTo(2));
        assertThat(detail(20, "$.viewer.enrollmentId")).isEqualTo(701);
        assertThat(detail(20, "$.viewer.enrollmentStatus")).isEqualTo("CONFIRMED");
        assertThat(detail(20, "$.viewer.canEnroll")).isEqualTo(false);
        assertThat(detail(99, "$.viewer.enrollmentId")).isNull();
        assertThat(detail(99, "$.viewer.canEnroll")).isEqualTo(true);
        assertThat((Object) read(get("/api/v1/courses", TINA), "$.content[0].enrollmentCount")).isEqualTo(2);
    }

    @Test
    void repeatedOrLateEnrollmentEventsChangeNothing() throws Exception {
        enrollment("EnrollmentConfirmed", 711, 20);
        enrollment("EnrollmentCompleted", 711, 20);
        enrollment("EnrollmentConfirmed", 711, 20);
        enrollment("EnrollmentRejected", 712, 21);
        enrollment("EnrollmentConfirmed", 713, 22); // sent last so earlier ones are done

        eventually(() -> assertThat(detail(22, "$.viewer.enrollmentId")).isEqualTo(713));
        assertThat(detail(20, "$.enrollmentCount")).isEqualTo(2);
        assertThat(detail(20, "$.viewer.enrollmentStatus")).isEqualTo("COMPLETED");
        assertThat(detail(21, "$.viewer.enrollmentId")).isNull();
    }

    @Test
    void aCancelledEnrollmentNoLongerCounts() throws Exception {
        enrollment("EnrollmentConfirmed", 721, 20);
        enrollment("EnrollmentCancelled", 721, 20);
        enrollment("EnrollmentConfirmed", 722, 22);

        eventually(() -> assertThat(detail(22, "$.viewer.enrollmentId")).isEqualTo(722));
        assertThat(detail(20, "$.enrollmentCount")).isEqualTo(1);
        assertThat(detail(20, "$.viewer.enrollmentId")).isNull();
        assertThat(detail(20, "$.viewer.canEnroll")).isEqualTo(true);
    }

    @Test
    void theLatestRatingWinsEvenWhenAnOlderOneArrivesLast() throws Exception {
        assertThat(detail(20, "$.averageRating")).isNull();

        rating(4.5, 2, Instant.now());
        rating(1.0, 1, Instant.now().minus(1, HOURS));
        review("ReviewCreated", 801, 721, 20);

        eventually(() -> assertThat(detail(20, "$.viewer.reviewId")).isEqualTo(801));
        assertThat(detail(20, "$.averageRating")).isEqualTo(4.5);
        assertThat(detail(20, "$.reviewCount")).isEqualTo(2);
        assertThat((Object) read(get("/api/v1/courses", TINA), "$.content[0].averageRating")).isEqualTo(4.5);
    }

    @Test
    void theAverageDisappearsWhenTheLastReviewDoes() throws Exception {
        rating(5.0, 1, Instant.now().minusSeconds(5));
        eventually(() -> assertThat(detail(20, "$.averageRating")).isEqualTo(5.0));

        rating(null, 0, Instant.now());

        eventually(() -> assertThat(detail(20, "$.reviewCount")).isEqualTo(0));
        assertThat(detail(20, "$.averageRating")).isNull();
    }

    @Test
    void aDeletedReviewCanBeWrittenAgain() throws Exception {
        enrollment("EnrollmentCompleted", 731, 20);
        review("ReviewCreated", 811, 731, 20);
        eventually(() -> assertThat(detail(20, "$.viewer.reviewId")).isEqualTo(811));

        review("ReviewDeleted", 811, 731, 20);

        eventually(() -> assertThat(detail(20, "$.viewer.reviewId")).isNull());
        assertThat(detail(20, "$.viewer.enrollmentStatus")).isEqualTo("COMPLETED");
    }

    @Test
    void reviewEventsThisServiceDoesNotKnowAreSkipped() throws Exception {
        review("ReviewModerated", 821, 741, 20);
        review("ReviewCreated", 822, 742, 21);

        eventually(() -> assertThat(detail(21, "$.viewer.reviewId")).isEqualTo(822));
        assertThat(detail(20, "$.viewer.reviewId")).isNull();
    }

    @Test
    void anEnrolledLearnerCanStillOpenTheCourseAfterItIsArchived() throws Exception {
        enrollment("EnrollmentConfirmed", 751, 20);
        eventually(() -> assertThat(detail(20, "$.viewer.enrollmentId")).isEqualTo(751));

        patch("/api/v1/courses/" + courseId + "/archive", TINA);

        assertThat(detail(20, "$.status")).isEqualTo("ARCHIVED");
        get("/api/v1/courses/" + courseId, TestTokens.learner(99)).andExpect(status().isForbidden());
    }

    private void enrollment(String type, long enrollmentId, long learnerId) {
        kafka.send(ENROLLMENTS, "one-partition", KafkaProbe.event(UUID.randomUUID().toString(), type, """
                {"enrollmentId": %d, "learnerId": "%s", "courseId": %d}""".formatted(enrollmentId, TestTokens.id(learnerId), courseId)));
    }

    private void review(String type, long reviewId, long enrollmentId, long learnerId) {
        kafka.send(REVIEWS, String.valueOf(courseId), KafkaProbe.event(UUID.randomUUID().toString(), type, """
                {"reviewId": %d, "enrollmentId": %d, "learnerId": "%s", "courseId": %d}"""
                .formatted(reviewId, enrollmentId, TestTokens.id(learnerId), courseId)));
    }

    private void rating(Double average, int count, Instant when) {
        kafka.send(REVIEWS, String.valueOf(courseId), KafkaProbe.event(UUID.randomUUID().toString(), "CourseRatingChanged", when, """
                {"courseId": %d, "averageRating": %s, "reviewCount": %d}""".formatted(courseId, average, count)));
    }

    private Object detail(long learnerId, String path) throws Exception {
        return read(get("/api/v1/courses/" + courseId, TestTokens.learner(learnerId)), path);
    }

    private static void eventually(ThrowingRunnable check) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(check);
    }
}
