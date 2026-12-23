package com.project3.lms.catalog.api;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.Test;

class CourseLifecycleTest extends ServiceTest {

    private static final String TINA = TestTokens.trainer(10);
    private static final String OTHER_TRAINER = TestTokens.trainer(11);
    private static final String ADMIN = TestTokens.admin(1);

    @Test
    void aNewCourseIsADraftOwnedByItsTrainer() throws Exception {
        call("POST", "/api/v1/courses", TINA, course("Intro to Java", "Programming"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.courseId").isNumber())
                .andExpect(jsonPath("$.title").value("Intro to Java"))
                .andExpect(jsonPath("$.description").value("About Intro to Java"))
                .andExpect(jsonPath("$.category").value("Programming"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.trainerId").value(TestTokens.id(10).toString()))
                .andExpect(jsonPath("$.trainerName").value("Tina Trainer"))
                .andExpect(jsonPath("$.viewer.canEdit").value(true))
                .andExpect(jsonPath("$.viewer.canEnroll").value(false));
    }

    @Test
    void theTrainersEmailIsShownWhenTheTokenHasNoName() throws Exception {
        call("POST", "/api/v1/courses", TestTokens.withoutName(10, "TRAINER"), course("Java", "Programming"))
                .andExpect(jsonPath("$.trainerName").value("user10@lms.test"));
    }

    @Test
    void theCategoryIsOptional() throws Exception {
        call("POST", "/api/v1/courses", TINA, """
                {"title": "Java", "description": "Basics", "category": "  "}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category", nullValue()));
    }

    @Test
    void missingFieldsAreListedOneByOne() throws Exception {
        call("POST", "/api/v1/courses", TINA, """
                {"title": " ", "description": ""}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'title')].message").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'description')].message").exists());
    }

    @Test
    void unreadableJsonIsABadRequest() throws Exception {
        call("POST", "/api/v1/courses", TINA, "{oops")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void theOwnerCanEditACourse() throws Exception {
        long id = createCourse(TINA, "Java", "Programming");

        call("PUT", "/api/v1/courses/" + id, TINA, course("Modern Java", "Backend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Modern Java"))
                .andExpect(jsonPath("$.category").value("Backend"));
    }

    @Test
    void anotherTrainerCannotTouchTheCourse() throws Exception {
        long id = createCourse(TINA, "Java", "Programming");

        call("PUT", "/api/v1/courses/" + id, OTHER_TRAINER, course("Mine now", "X"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_COURSE_OWNER"));
        patch("/api/v1/courses/" + id + "/publish", OTHER_TRAINER).andExpect(status().isForbidden());
        patch("/api/v1/courses/" + id + "/archive", OTHER_TRAINER).andExpect(status().isForbidden());
    }

    @Test
    void anAdminCanManageAnyCourse() throws Exception {
        long id = createCourse(TINA, "Java", "Programming");

        call("PUT", "/api/v1/courses/" + id, ADMIN, course("Java 25", "Programming")).andExpect(status().isOk());
        patch("/api/v1/courses/" + id + "/publish", ADMIN).andExpect(status().isOk());
    }

    @Test
    void aCourseGoesFromDraftToPublishedToArchived() throws Exception {
        long id = createCourse(TINA, "Java", "Programming");

        patch("/api/v1/courses/" + id + "/publish", TINA)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        patch("/api/v1/courses/" + id + "/archive", TINA)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED"));
    }

    @Test
    void anArchivedCourseStaysArchived() throws Exception {
        long id = publishedCourse(TINA, "Java", "Programming");
        patch("/api/v1/courses/" + id + "/archive", TINA);

        patch("/api/v1/courses/" + id + "/publish", TINA)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    @Test
    void aDraftMustBePublishedBeforeItIsArchived() throws Exception {
        long id = createCourse(TINA, "Abandoned", "X");

        patch("/api/v1/courses/" + id + "/archive", TINA)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    @Test
    void publishingOrArchivingTwiceIsAConflict() throws Exception {
        long id = publishedCourse(TINA, "Published", "X");
        patch("/api/v1/courses/" + id + "/publish", TINA)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));

        patch("/api/v1/courses/" + id + "/archive", TINA);
        patch("/api/v1/courses/" + id + "/archive", TINA).andExpect(status().isConflict());
    }

    @Test
    void aTrainerCannotHaveTwoCoursesWithTheSameTitle() throws Exception {
        createCourse(TINA, "Java", "Programming");
        long other = createCourse(TINA, "Kotlin", "Programming");

        call("POST", "/api/v1/courses", TINA, course(" java ", "X"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_TITLE"));
        call("PUT", "/api/v1/courses/" + other, TINA, course("JAVA", "X")).andExpect(status().isConflict());
        call("PUT", "/api/v1/courses/" + other, TINA, course("Kotlin", "Mobile")).andExpect(status().isOk());
        call("POST", "/api/v1/courses", OTHER_TRAINER, course("Java", "X")).andExpect(status().isCreated());
    }

    @Test
    void anEditOnlyChangesTheFieldsItSends() throws Exception {
        long id = createCourse(TINA, "Java", "Programming");

        call("PUT", "/api/v1/courses/" + id, TINA, """
                {"description": "New description"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Java"))
                .andExpect(jsonPath("$.category").value("Programming"))
                .andExpect(jsonPath("$.description").value("New description"));
        call("PUT", "/api/v1/courses/" + id, TINA, """
                {"category": ""}""").andExpect(jsonPath("$.category", nullValue()));
        call("PUT", "/api/v1/courses/" + id, TINA, """
                {"title": ""}""").andExpect(status().isBadRequest());
    }

    @Test
    void anArchivedCourseCannotBeEdited() throws Exception {
        long id = publishedCourse(TINA, "Java Old", "Programming");
        patch("/api/v1/courses/" + id + "/archive", TINA);

        call("PUT", "/api/v1/courses/" + id, TINA, course("New", "X"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_ARCHIVED"));
    }

    @Test
    void anUnknownCourseIsNotFound() throws Exception {
        get("/api/v1/courses/999", TINA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
        patch("/api/v1/courses/999/publish", TINA).andExpect(status().isNotFound());
    }

    @Test
    void aCourseIdThatIsNotANumberIsABadRequest() throws Exception {
        get("/api/v1/courses/abc", TINA).andExpect(status().isBadRequest());
    }
}
