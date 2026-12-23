package com.project3.lms.catalog.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.Test;

class CourseCatalogueTest extends ServiceTest {

    private static final String TINA = TestTokens.trainer(10);
    private static final String LEO = TestTokens.learner(20);

    @Test
    void theCatalogueOnlyShowsPublishedCourses() throws Exception {
        createCourse(TINA, "Hidden draft", "X");
        publishedCourse(TINA, "Java", "Programming");
        long archived = publishedCourse(TINA, "Old", "X");
        patch("/api/v1/courses/" + archived + "/archive", TINA);

        get("/api/v1/courses", LEO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Java"))
                .andExpect(jsonPath("$.content[0].trainerName").value("Tina Trainer"));
    }

    @Test
    void searchLooksInTitleDescriptionAndCategoryIgnoringCase() throws Exception {
        publishedCourse(TINA, "Java Basics", "Programming");
        publishedCourse(TINA, "Docker", "Cloud");
        int kafka = read(call("POST", "/api/v1/courses", TINA, """
                {"title": "Kafka", "description": "Events for JAVA people", "category": "Data"}"""), "$.courseId");
        patch("/api/v1/courses/" + kafka + "/publish", TINA);

        get("/api/v1/courses?q=java", LEO).andExpect(jsonPath("$.content[*].title", containsInAnyOrder("Java Basics", "Kafka")));
        get("/api/v1/courses?q=CLOUD", LEO).andExpect(jsonPath("$.content[*].title", contains("Docker")));
    }

    @Test
    void searchTreatsWildcardsAsPlainText() throws Exception {
        publishedCourse(TINA, "Java", "Programming");
        publishedCourse(TINA, "100% Java", "Programming");

        get("/api/v1/courses?q=%25", LEO).andExpect(jsonPath("$.content[*].title", contains("100% Java")));
        get("/api/v1/courses?q=_", LEO).andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void theCatalogueCanBeFilteredByCategory() throws Exception {
        publishedCourse(TINA, "Java", "Programming");
        publishedCourse(TINA, "Docker", "Cloud");

        get("/api/v1/courses?category=cloud", LEO).andExpect(jsonPath("$.content[*].title", contains("Docker")));
    }

    @Test
    void resultsAreSortedAndPaged() throws Exception {
        publishedCourse(TINA, "B", "X");
        publishedCourse(TINA, "C", "X");
        publishedCourse(TINA, "A", "X");

        get("/api/v1/courses?sort=title,desc&size=2", LEO)
                .andExpect(jsonPath("$.content[*].title", contains("C", "B")))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        get("/api/v1/courses?sort=title,desc&size=2&page=1", LEO).andExpect(jsonPath("$.content[*].title", contains("A")));
    }

    @Test
    void sortingIsAscendingUnlessAskedOtherwise() throws Exception {
        publishedCourse(TINA, "B", "X");
        publishedCourse(TINA, "A", "X");

        get("/api/v1/courses?sort=title", LEO).andExpect(jsonPath("$.content[*].title", contains("A", "B")));
    }

    @Test
    void sortingByCategoryKeepsCoursesThatHaveNone() throws Exception {
        publishedCourse(TINA, "Docker", "Cloud");
        publishedCourse(TINA, "Loose", "");

        get("/api/v1/courses?sort=category,asc", LEO).andExpect(jsonPath("$.content[*].title", contains("Docker", "Loose")));
    }

    @Test
    void anUnknownSortFieldOrPageSizeIsABadRequest() throws Exception {
        get("/api/v1/courses?sort=trainerId,asc", LEO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SORT"));
        get("/api/v1/courses?size=1000", LEO).andExpect(status().isBadRequest());
        get("/api/v1/courses?page=-1", LEO).andExpect(status().isBadRequest());
    }

    @Test
    void categoriesOfPublishedCoursesAreSharedAcrossSpellingsAndListedInOrder() throws Exception {
        publishedCourse(TINA, "One", "Programming");
        publishedCourse(TINA, "Two", "programming ");
        publishedCourse(TINA, "Three", "Cloud");
        createCourse(TINA, "Draft", "Secret plans");

        get("/api/v1/courses/categories", LEO).andExpect(jsonPath("$", contains("Cloud", "Programming")));
    }

    @Test
    void aTrainerSeesAllOfTheirOwnCoursesAndNobodyElses() throws Exception {
        createCourse(TINA, "My draft", "X");
        publishedCourse(TINA, "My published", "X");
        createCourse(TestTokens.trainer(11), "Not mine", "X");

        get("/api/v1/courses/mine?size=100", TINA)
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder("My draft", "My published")));
    }

    @Test
    void anAdminSeesEveryCourseAndCanFilterByStatus() throws Exception {
        createCourse(TINA, "Draft", "X");
        publishedCourse(TestTokens.trainer(11), "Published", "X");
        String admin = TestTokens.admin(1);

        get("/api/v1/admin/courses", admin).andExpect(jsonPath("$.totalElements").value(2));
        get("/api/v1/admin/courses?status=DRAFT", admin).andExpect(jsonPath("$.content[*].title", contains("Draft")));
        get("/api/v1/admin/courses?status=NOPE", admin).andExpect(status().isBadRequest());
    }

    @Test
    void onlyItsTrainerAnAdminOrAnEnrolledLearnerCanSeeAnUnpublishedCourse() throws Exception {
        long id = createCourse(TINA, "Secret", "X");

        get("/api/v1/courses/" + id, LEO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COURSE_NOT_PUBLISHED"));
        get("/api/v1/courses/" + id, TestTokens.trainer(11)).andExpect(status().isForbidden());
        get("/api/v1/courses/" + id, TINA).andExpect(status().isOk());
        get("/api/v1/courses/" + id, TestTokens.admin(1)).andExpect(status().isOk());
    }

    @Test
    void aLearnerCanEnrolInAPublishedCourseButNotEditIt() throws Exception {
        long id = publishedCourse(TINA, "Java", "Programming");

        get("/api/v1/courses/" + id, LEO)
                .andExpect(jsonPath("$.viewer.loggedIn").value(true))
                .andExpect(jsonPath("$.viewer.canEnroll").value(true))
                .andExpect(jsonPath("$.viewer.canEdit").value(false));
    }
}
