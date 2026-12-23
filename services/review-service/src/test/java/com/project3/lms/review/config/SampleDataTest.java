package com.project3.lms.review.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.review.ServiceTest;
import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "app.seed.enabled=true")
class SampleDataTest extends ServiceTest {

    @Autowired
    SampleData sampleData;

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "stage"})
    void eachEnvironmentsDataLoadsAndLoadingTwiceChangesNothing(String environment) {
        sampleData.load(environment);
        long courses = count("review");

        sampleData.load(environment);

        assertThat(courses).isPositive();
        assertThat(count("review")).isEqualTo(courses);
    }

    @Test
    void devDataHasApprovedReviewsWithARating() throws Exception {
        sampleData.load("dev");

        assertThat(jdbc.queryForObject("select count(*) from review where status = 'APPROVED'", Long.class)).isPositive();
        assertThat((Object) read(get("/api/v1/courses/1/rating-summary", TestTokens.learner(201)), "$.averageRating")).isNotNull();
    }

    @Test
    void aSeededLearnerCanReviewAFinishedCourseTheyHaveNotReviewed() throws Exception {
        sampleData.load("dev");

        call("POST", "/api/v1/enrollments/310/reviews", TestTokens.learner(210), """
                {"rating": 5}""").andExpect(status().isCreated());
    }

    @Test
    void aMissingEnvironmentFileIsSkipped() {
        sampleData.load("prod");

        assertThat(count("review")).isZero();
    }

    private long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }
}
