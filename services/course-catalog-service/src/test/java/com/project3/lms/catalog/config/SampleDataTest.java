package com.project3.lms.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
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
        long courses = count("course");

        sampleData.load(environment);

        assertThat(courses).isPositive();
        assertThat(count("course")).isEqualTo(courses);
    }

    @Test
    void devDataHasPublishedCoursesForTheCatalogue() throws Exception {
        sampleData.load("dev");

        assertThat(jdbc.queryForObject("select count(*) from course where status = 'PUBLISHED'", Long.class)).isGreaterThanOrEqualTo(4);
        assertThat((Integer) read(get("/api/v1/courses", TestTokens.learner(201)), "$.totalElements")).isGreaterThanOrEqualTo(4);
    }

    @Test
    void newCoursesStillGetFreeIdsAfterLoading() throws Exception {
        sampleData.load("dev");

        call("POST", "/api/v1/courses", TestTokens.trainer(101), course("Brand new", "X")).andExpect(status().isCreated());
    }

    @Test
    void aMissingEnvironmentFileIsSkipped() {
        sampleData.load("prod");

        assertThat(count("course")).isZero();
    }

    private long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }
}
