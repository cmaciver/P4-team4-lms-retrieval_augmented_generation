package com.project3.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.project3.lms.application.service.CourseCompletionService;
import com.project3.lms.domain.Enrollment;
import com.project3.lms.infrastructure.persistence.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** A course is finished when the required lessons are done AND every published quiz is passed. */
class CourseCompletionTest extends ServiceTest {

    @Autowired
    EnrollmentRepository enrollmentRepository;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    CourseCompletionService completion;

    @Test
    void withoutQuizzesTheLessonsAreEnough() throws Exception {
        long id = enrolled(LENA, JAVA);

        finishLessons();

        assertStatus("COMPLETED");
        assertThat(sent("EnrollmentCompleted")).singleElement()
                .satisfies(event -> assertThat(event.path("enrollmentId").asLong()).isEqualTo(id));
    }

    @Test
    void lessonsFirstThenTheQuiz() throws Exception {
        JsonNode quiz = savedQuiz("Quiz");
        enrolled(LENA, JAVA);

        finishLessons();
        assertStatus("CONFIRMED");

        submit(quiz, false).andExpect(jsonPath("$.courseCompleted").value(false));
        assertStatus("CONFIRMED");
        submit(quiz, true).andExpect(jsonPath("$.courseCompleted").value(true));
        assertStatus("COMPLETED");
    }

    @Test
    void theQuizFirstThenTheLessons() throws Exception {
        JsonNode quiz = savedQuiz("Quiz");
        enrolled(LENA, JAVA);

        submit(quiz, true).andExpect(jsonPath("$.courseCompleted").value(false));
        assertStatus("CONFIRMED");
        finishLessons();
        assertStatus("COMPLETED");
    }

    @Test
    void everyPublishedQuizCountsButDraftsDont() throws Exception {
        JsonNode first = savedQuiz("First");
        JsonNode second = savedQuiz("Second");
        Map<String, Object> draft = quiz("Draft");
        draft.put("published", false);
        post(TOM, "/courses/" + JAVA + "/assessments", draft);
        enrolled(LENA, JAVA);
        finishLessons();

        submit(first, true);
        submit(first, true);   // passing one twice isn't passing two
        assertStatus("CONFIRMED");
        submit(second, true);
        assertStatus("COMPLETED");
    }

    @Test
    void itIsAnnouncedOnce() throws Exception {
        JsonNode quiz = savedQuiz("Quiz");
        enrolled(LENA, JAVA);
        finishLessons();
        submit(quiz, true);
        submit(quiz, true);
        finishLessons();

        assertThat(sent("EnrollmentCompleted")).hasSize(1);
    }

    @Test
    void finishingLessonsWithoutAnEnrollmentChangesNothing() throws Exception {
        finishLessons();
        assertThat(sent("EnrollmentCompleted")).isEmpty();
    }

    @Test
    void aProgressUpdateInFlightDoesNotUndoCompletion() throws Exception {
        enrolled(LENA, JAVA);

        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            Enrollment stale = enrollmentRepository.findByUserIdAndCourseId(LENA_ID, JAVA).orElseThrow();
            Thread other = new Thread(() -> {
                try {
                    finishLessons();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            stale.setProgressPercent(50);
        });

        assertStatus("COMPLETED");
    }

    @Test
    void lessonsFinishedWhileAQuizIsMarkedStillCompleteTheCourse() throws Exception {
        long id = enrolled(LENA, JAVA);

        Boolean completed = new TransactionTemplate(transactions).execute(status -> {
            enrollmentRepository.findByUserIdAndCourseId(LENA_ID, JAVA).orElseThrow();
            Thread other = new Thread(() ->
                    jdbc.update("update enrollments set lessons_completed = true where enrollment_id = ?", id));
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return completion.checkAndComplete(LENA_ID, JAVA);
        });

        assertThat(completed).isTrue();
        assertStatus("COMPLETED");
    }

    private void finishLessons() throws Exception {
        hear("CourseCompleted", Map.of("learnerId", LENA_ID, "courseId", JAVA, "requiredLessons", 1));
    }

    private ResultActions submit(JsonNode quiz, boolean pass) throws Exception {
        return post(LENA, assessment(quiz) + "/attempts", pass ? answers(quiz, 0, 1) : answers(quiz, 1, 0));
    }

    private void assertStatus(String expected) throws Exception {
        get(LENA, "/enrollments").andExpect(jsonPath("$.content[0].status").value(expected));
    }
}
