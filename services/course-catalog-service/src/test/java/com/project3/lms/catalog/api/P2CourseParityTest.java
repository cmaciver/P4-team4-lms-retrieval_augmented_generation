package com.project3.lms.catalog.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P2 CourseApiTest cases against this service. */
class P2CourseParityTest extends ServiceTest {

    private static final String TRAINER = TestTokens.trainer(10);
    private static final String OTHER_TRAINER = TestTokens.trainer(11);
    private static final String LEARNER = TestTokens.learner(20);
    private static final String LEARNER2 = TestTokens.learner(21);
    private static final String ADMIN = TestTokens.admin(1);

    private long course;
    private long draft;

    @BeforeEach
    void p2Data() throws Exception {
        course = publishedCourse(TRAINER, "Java 101", "Programming");
        draft = createCourse(TRAINER, "Draft Course", "Programming");
        enrolled(900_000 + course, course, 20, "CONFIRMED");
    }

    // ---------- catalogue ----------

    @Test
    void catalogueIsPublicAndShowsPublishedOnly() throws Exception {
        get("/api/v1/courses", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains("Java 101")))
                .andExpect(jsonPath("$.content[0].enrollmentCount").value(1))
                .andExpect(jsonPath("$.content[0].averageRating").value(nullValue()));
    }

    @Test
    void catalogueSearchCategoryAndSort() throws Exception {
        publishedCourse(OTHER_TRAINER, "Advanced Java", "Programming");
        publishedCourse(TRAINER, "SQL Basics", "Data");

        get("/api/v1/courses?q=java&sort=title,desc", null)
                .andExpect(jsonPath("$.content[*].title", contains("Java 101", "Advanced Java")));
        get("/api/v1/courses?category=Data", null)
                .andExpect(jsonPath("$.content[*].title", contains("SQL Basics")));
        get("/api/v1/courses?q=%20&category=%20&sort=", null)
                .andExpect(jsonPath("$.totalElements").value(3));
        get("/api/v1/courses/categories", TRAINER)
                .andExpect(jsonPath("$", containsInAnyOrder("Programming", "Data")));
    }

    @Test
    void catalogueCanSortByCreationDate() throws Exception {
        publishedCourse(TRAINER, "Newer", "Programming");

        get("/api/v1/courses?sort=createdAt,desc", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains("Newer", "Java 101")));
    }

    @Test
    void badPagingOrSortIsRejected() throws Exception {
        get("/api/v1/courses?sort=password", null).andExpect(status().isBadRequest());
        get("/api/v1/courses?page=-1", null).andExpect(status().isBadRequest());
        get("/api/v1/courses?size=0", null).andExpect(status().isBadRequest());
        get("/api/v1/courses?size=101", null).andExpect(status().isBadRequest());
        get("/api/v1/courses?page=abc", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    // ---------- trainer and admin lists ----------

    @Test
    void mineShowsTheTrainersOwnCoursesInAnyStatus() throws Exception {
        get("/api/v1/courses/mine", TRAINER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.content[*].title", containsInAnyOrder("Java 101", "Draft Course")));
        get("/api/v1/courses/mine", OTHER_TRAINER).andExpect(jsonPath("$.content", hasSize(0)));
        get("/api/v1/courses/mine", LEARNER).andExpect(status().isForbidden());
    }

    @Test
    void adminCoursesAllOrByStatus() throws Exception {
        get("/api/v1/admin/courses", ADMIN)
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.size").value(50));
        get("/api/v1/admin/courses?status=DRAFT", ADMIN)
                .andExpect(jsonPath("$.content[*].title", contains("Draft Course")));
        get("/api/v1/admin/courses", TRAINER).andExpect(status().isForbidden());
    }

    // ---------- details ----------

    @Test
    void anonymousDetailsArePublishedOnly() throws Exception {
        get("/api/v1/courses/" + course, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Java 101"))
                .andExpect(jsonPath("$.trainerName").value("Tina Trainer"))
                .andExpect(jsonPath("$.viewer.loggedIn").value(false))
                .andExpect(jsonPath("$.viewer.canEdit").value(false))
                .andExpect(jsonPath("$.viewer.canEnroll").value(false));
        get("/api/v1/courses/" + draft, null).andExpect(status().isForbidden());
        get("/api/v1/courses/999999", null).andExpect(status().isNotFound());
    }

    @Test
    void viewerInfoDependsOnWhoIsAsking() throws Exception {
        get("/api/v1/courses/" + course, LEARNER)
                .andExpect(jsonPath("$.viewer.loggedIn").value(true))
                .andExpect(jsonPath("$.viewer.canEnroll").value(false))
                .andExpect(jsonPath("$.viewer.enrollmentId").value(900_000 + course))
                .andExpect(jsonPath("$.viewer.enrollmentStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.viewer.reviewId").value(nullValue()));
        get("/api/v1/courses/" + course, LEARNER2)
                .andExpect(jsonPath("$.viewer.canEnroll").value(true))
                .andExpect(jsonPath("$.viewer.enrollmentId").value(nullValue()));
        get("/api/v1/courses/" + draft, TRAINER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewer.canEdit").value(true));
        get("/api/v1/courses/" + draft, ADMIN).andExpect(jsonPath("$.viewer.canEdit").value(true));
        get("/api/v1/courses/" + draft, OTHER_TRAINER).andExpect(status().isForbidden());
    }

    @Test
    void aCancelledEnrollmentCountsAsNotEnrolled() throws Exception {
        patch("/api/v1/courses/" + draft + "/publish", TRAINER);
        patch("/api/v1/courses/" + draft + "/archive", TRAINER);
        enrolled(910_000 + draft, draft, 21, "REJECTED");

        get("/api/v1/courses/" + draft, LEARNER2).andExpect(status().isForbidden());
        get("/api/v1/courses/" + course, LEARNER2).andExpect(jsonPath("$.viewer.canEnroll").value(true));
    }

    @Test
    void cancelledEnrollmentsAreNotCounted() throws Exception {
        enrolled(920_000 + course, course, 21, "REJECTED");

        get("/api/v1/courses/" + course, null).andExpect(jsonPath("$.enrollmentCount").value(1));
    }

    // ---------- create and update ----------

    @Test
    void aTrainerCreatesADraftWithTrimmedText() throws Exception {
        call("POST", "/api/v1/courses", TRAINER, """
                {"title":"  Spring Boot ","description":" REST APIs ","category":"  "}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Spring Boot"))
                .andExpect(jsonPath("$.description").value("REST APIs"))
                .andExpect(jsonPath("$.category").value(nullValue()))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.trainerId").value(TestTokens.id(10).toString()))
                .andExpect(jsonPath("$.viewer.canEdit").value(true));
    }

    @Test
    void createRules() throws Exception {
        call("POST", "/api/v1/courses", LEARNER, """
                {"title":"Mine","description":"x"}""").andExpect(status().isForbidden());
        call("POST", "/api/v1/courses", TRAINER, """
                {"title":"java 101","description":"dup"}""").andExpect(status().isConflict());
        call("POST", "/api/v1/courses", TRAINER, """
                {"title":"","description":""}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("title", "description")));
    }

    @Test
    void updateByOwnerOrAdmin() throws Exception {
        call("PUT", "/api/v1/courses/" + course, TRAINER, """
                {"title":"Java 102","description":"Updated","category":"Code"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Java 102"))
                .andExpect(jsonPath("$.category").value("Code"));
        call("PUT", "/api/v1/courses/" + course, ADMIN, """
                {"category":""}""")
                .andExpect(jsonPath("$.title").value("Java 102"))
                .andExpect(jsonPath("$.category").value(nullValue()));
        call("PUT", "/api/v1/courses/" + course, OTHER_TRAINER, "{}").andExpect(status().isForbidden());
        call("PUT", "/api/v1/courses/999999", TRAINER, "{}").andExpect(status().isNotFound());
        call("PUT", "/api/v1/courses/" + course, TRAINER, """
                {"title":"Draft Course"}""").andExpect(status().isConflict());
    }

    @Test
    void anArchivedCourseCannotBeUpdated() throws Exception {
        patch("/api/v1/courses/" + course + "/archive", TRAINER);

        call("PUT", "/api/v1/courses/" + course, TRAINER, """
                {"title":"New"}""").andExpect(status().isConflict());
    }

    // ---------- lifecycle ----------

    @Test
    void publishingTwiceIsAConflict() throws Exception {
        patch("/api/v1/courses/" + draft + "/publish", TRAINER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        patch("/api/v1/courses/" + draft + "/publish", TRAINER).andExpect(status().isConflict());
    }

    @Test
    void archivingIsFinal() throws Exception {
        patch("/api/v1/courses/" + course + "/archive", OTHER_TRAINER).andExpect(status().isForbidden());
        patch("/api/v1/courses/" + course + "/archive", TRAINER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        patch("/api/v1/courses/" + course + "/archive", TRAINER).andExpect(status().isConflict());
        get("/api/v1/courses", null).andExpect(jsonPath("$.totalElements").value(0));
        patch("/api/v1/courses/" + course + "/publish", ADMIN).andExpect(status().isConflict());
        patch("/api/v1/courses/999999/archive", TRAINER).andExpect(status().isNotFound());
    }

    @Test
    void onlyPublishedCoursesCanBeArchived() throws Exception {
        patch("/api/v1/courses/" + draft + "/archive", TRAINER)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    private void enrolled(long enrollmentId, long courseId, long learnerId, String status) {
        jdbc.update("insert into course_enrollment (enrollment_id, course_id, learner_id, status) values (?, ?, ?, ?)",
                enrollmentId, courseId, TestTokens.id(learnerId).toString(), status);
    }
}
