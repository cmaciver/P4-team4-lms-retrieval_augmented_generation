package com.project3.lms;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EnrollmentApiTest extends ServiceTest {

    private static final String ENROLL = "/courses/" + JAVA + "/enrollments";

    // ---- enrolling ----

    @Test
    void enrollingWaitsForTheCatalogToApprove() throws Exception {
        long id = read(post(LENA, ENROLL, null)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))).path("enrollmentId").asLong();
        assertThat(sent("ValidateCourse")).singleElement().satisfies(command -> {
            assertThat(command.path("courseId").asLong()).isEqualTo(JAVA);
            assertThat(command.path("learnerId").asText()).isEqualTo(LENA_ID.toString());
        });

        hear("CourseValidated", reply(id, null));

        get(LENA, "/enrollments/" + id).andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertThat(sent("EnrollmentConfirmed")).singleElement().satisfies(event -> {
            assertThat(event.path("enrollmentId").asLong()).isEqualTo(id);
            assertThat(event.path("learnerId").asText()).isEqualTo(LENA_ID.toString());
        });
    }

    @Test
    void theSameApprovalTwiceIsAnnouncedOnce() throws Exception {
        long id = read(post(LENA, ENROLL, null)).path("enrollmentId").asLong();
        String approval = message("CourseValidated", reply(id, null));

        hear(approval);
        hear(approval);

        assertThat(sent("EnrollmentConfirmed")).hasSize(1);
    }

    @Test
    void aRejectedLearnerCanTryAgainUnderANewId() throws Exception {
        long first = read(post(LENA, ENROLL, null)).path("enrollmentId").asLong();
        hear("CourseRejected", reply(first, "COURSE_NOT_PUBLISHED"));
        get(LENA, "/enrollments/" + first).andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(sent("EnrollmentCancelled")).hasSize(1);

        // Other services ignore an id they saw cancelled, so it must be a different one
        assertThat(enrolled(LENA, JAVA)).isNotEqualTo(first);
        get(LENA, "/enrollments").andExpect(jsonPath("$.content[*].status", contains("CONFIRMED")));
    }

    @Test
    void enrollingTwiceIs409() throws Exception {
        enrolled(LENA, JAVA);
        post(LENA, ENROLL, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You are already enrolled in this course."));
    }

    @Test
    void onlyLearnersEnroll() throws Exception {
        post(TINA, ENROLL, null).andExpect(status().isForbidden());
        post(null, ENROLL, null).andExpect(status().isUnauthorized());
    }

    @Test
    void aTrainerWhoIsAlsoALearnerCantJoinTheirOwnCourse() throws Exception {
        post(TestTokens.token(TOM_ID, "TRAINER", "LEARNER"), ENROLL, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can't enroll in your own course."));
    }

    // ---- my enrollments ----

    @Test
    void myEnrollmentsShowTheCourseAndProgress() throws Exception {
        enrolled(LENA, JAVA);
        hear("LessonCompleted", Map.of("learnerId", LENA_ID, "courseId", JAVA, "completionPercent", 50));

        get(LENA, "/enrollments")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].courseTitle").value("Java 101"))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].progressPercent").value(50))
                // With a zone, so the browser shows the right local time
                .andExpect(jsonPath("$.content[0].enrolledAt").value(endsWith("Z")));
        get(LEO, "/enrollments").andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void myEnrollmentsCanBeFiltered() throws Exception {
        enrolled(LENA, JAVA);
        get(LENA, "/enrollments?status=CONFIRMED").andExpect(jsonPath("$.content", hasSize(1)));
        get(LENA, "/enrollments?status=COMPLETED").andExpect(jsonPath("$.content", hasSize(0)));
        get(LENA, "/enrollments?status=NOPE").andExpect(status().isBadRequest());
        get(LENA, "/enrollments?size=1000").andExpect(status().isBadRequest());
    }

    @Test
    void someoneElsesEnrollmentIs404() throws Exception {
        long id = enrolled(LENA, JAVA);
        get(LEO, "/enrollments/" + id).andExpect(status().isNotFound());
    }

    // ---- a course's learners ----

    @Test
    void theTrainerAndAdminsSeeWhoIsEnrolled() throws Exception {
        enrolled(LENA, JAVA);
        post(LEO, ENROLL, null);   // not approved yet, so not listed

        for (String token : new String[]{TOM, ADA}) {
            get(token, ENROLL)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].learnerName", contains("Lena Learner")))
                    .andExpect(jsonPath("$[0].email").value("lena@lms.test"))
                    .andExpect(jsonPath("$[0].learnerId").value(LENA_ID.toString()));
        }
    }

    @Test
    void aCourseWithNoLearnersIsAnEmptyList() throws Exception {
        get(TOM, ENROLL).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void aLearnerWeHaveNoNameForIsStillListed() throws Exception {
        enrolled(LENA, JAVA);
        jdbc.execute("delete from user_ref");
        get(TOM, ENROLL).andExpect(jsonPath("$[0].learnerName").value("Learner"));
    }

    @Test
    void nobodyElseSeesTheLearners() throws Exception {
        get(TINA, ENROLL).andExpect(status().isForbidden());
        get(LENA, ENROLL).andExpect(status().isForbidden());
        get(TOM, "/courses/999/enrollments").andExpect(status().isNotFound());
    }
}
