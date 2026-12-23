package com.project3.lms.review.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;

import com.project3.lms.review.TestTokens;
import com.project3.lms.review.api.ReviewTest;
import com.project3.lms.review.infrastructure.messaging.KafkaProbe.Received;
import org.junit.jupiter.api.Test;

class ReviewEventsTest extends ReviewTest {

    @Test
    void theLifeOfAReviewIsAnnouncedInOrder() throws Exception {
        long enrollmentId = finishedCourse(20);
        int id = read(write(enrollmentId, LEO, 4, "Good"), "$.reviewId");
        moderate(id, "APPROVED");
        call("DELETE", "/api/v1/reviews/" + id, LEO, null);

        List<Received> heard = events(5);

        assertThat(heard).extracting(Received::type).containsExactly(
                "ReviewCreated", "ReviewModerated", "CourseRatingChanged", "ReviewDeleted", "CourseRatingChanged");
        assertThat(heard).extracting(Received::key).containsOnly(String.valueOf(courseId));
        assertThat(heard.get(0).payload().path("enrollmentId").asLong()).isEqualTo(enrollmentId);
        assertThat(heard.get(0).payload().path("learnerId").asText()).isEqualTo(TestTokens.id(20).toString());
        assertThat(heard.get(0).payload().path("rating").asInt()).isEqualTo(4);
        assertThat(heard.get(1).payload().path("status").asText()).isEqualTo("APPROVED");
        assertThat(heard.get(2).payload().path("averageRating").asDouble()).isEqualTo(4.0);
        assertThat(heard.get(2).payload().path("reviewCount").asLong()).isEqualTo(1);
        assertThat(heard.get(4).payload().path("averageRating").isNull()).isTrue();
        assertThat(heard.get(4).payload().path("reviewCount").asLong()).isZero();
        heard.forEach(EventContracts::check);
    }

    @Test
    void theRatingIsOnlyAnnouncedWhenItCouldHaveChanged() throws Exception {
        int id = review(20, 4);
        moderate(id, "REJECTED");
        moderate(id, "REJECTED");
        moderate(id, "APPROVED");

        assertThat(events(4)).extracting(Received::type).containsExactly(
                "ReviewCreated", "ReviewModerated", "ReviewModerated", "CourseRatingChanged");
    }

    @Test
    void hearingTwiceThatACourseWasFinishedIsHarmless() throws Exception {
        others.learnerFinishedCourse(5001, 20, courseId);
        others.learnerFinishedCourse(5001, 20, courseId);
        finishedCourse(21); // handled after the repeat

        assertThat(jdbc.queryForObject("select count(*) from eligibility_projection", Long.class)).isEqualTo(2);
    }

    @Test
    void aRenamedCourseGetsItsNewTitleAndOtherEventsAreSkipped() {
        others.send("enrollment.events", 1, "EnrollmentConfirmed", "{}");
        others.send("course.events", courseId, "CourseArchived", "{}");
        others.coursePublished(courseId, "Old title " + courseId);
        others.courseUpdated(courseId, "New title " + courseId);

        assertThat(jdbc.queryForList("select title from course_title where course_id = ?", String.class, courseId))
                .containsExactly("New title " + courseId);
    }

    @Test
    void anEditIsAnnouncedSoAdminsCanReviewItAgain() throws Exception {
        int id = approvedReview(20, 5);
        call("PUT", "/api/v1/reviews/" + id, TestTokens.token(20, "Learner 20", "LEARNER"), body(2, "Changed my mind"));

        List<Received> heard = events(5);

        assertThat(heard).extracting(Received::type).containsExactly(
                "ReviewCreated", "ReviewModerated", "CourseRatingChanged", "ReviewUpdated", "CourseRatingChanged");
        assertThat(heard.get(3).payload().path("rating").asInt()).isEqualTo(2);
        heard.forEach(EventContracts::check);
    }

    @Test
    void eventsCarryTheTraceIdOfTheRequestThatCausedThem() throws Exception {
        long enrollmentId = finishedCourse(20);
        mvc.perform(post("/api/v1/enrollments/" + enrollmentId + "/reviews")
                .header("Authorization", "Bearer " + LEO)
                .header("traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01")
                .contentType("application/json").content(body(5, "Traced")));

        Received created = events(1).getFirst();
        assertThat(created.event().path("traceId").asText()).isEqualTo("0af7651916cd43dd8448eb211c80319c");
        assertThat(created.traceparent()).matches("00-0af7651916cd43dd8448eb211c80319c-[0-9a-f]{16}-01");
    }

    @Test
    void aMessageThatCannotBeReadIsSetAsideAndTheNextOneStillWorks() {
        String broken = "not json " + courseId;
        kafka.send("enrollment.events", "1", broken);

        try (KafkaProbe deadLetters = new KafkaProbe(brokers(), "enrollment.events.DLT")) {
            assertThat(deadLetters.awaitRaw(broken)).isEqualTo(broken);
        }
        assertThat(finishedCourse(20)).isPositive();
    }

    private List<Received> events(int count) {
        try (KafkaProbe probe = new KafkaProbe(brokers(), "review.events")) {
            return probe.await(count, r -> r.payload().path("courseId").asLong() == courseId);
        }
    }
}
