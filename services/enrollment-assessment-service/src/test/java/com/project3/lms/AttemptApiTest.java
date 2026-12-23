package com.project3.lms;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Taking quizzes and reviewing attempts. Ported from P2's AssessmentApiTest. */
class AttemptApiTest extends ServiceTest {

    private JsonNode quiz;
    private String attempts;
    private String limit;

    @BeforeEach
    void lenaIsEnrolledAndThereIsAQuiz() throws Exception {
        quiz = savedQuiz("Quiz");
        attempts = assessment(quiz) + "/attempts";
        limit = assessment(quiz) + "/attempt-limit";
        enrolled(LENA, JAVA);
    }

    // ---- submitting ----

    @Test
    void attemptsAreGradedStraightAway() throws Exception {
        post(LENA, attempts, answers(quiz, 0, 0))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(50.0))
                .andExpect(jsonPath("$.passed").value(false))
                .andExpect(jsonPath("$.correctCount").value(1));
        post(LENA, attempts, answers(quiz, 0, 1))
                .andExpect(jsonPath("$.score").value(100.0))
                .andExpect(jsonPath("$.passed").value(true));

        get(LENA, "/courses/" + JAVA + "/assessments")
                .andExpect(jsonPath("$[0].attemptCount").value(2))
                .andExpect(jsonPath("$[0].bestScore").value(100.0))
                .andExpect(jsonPath("$[0].passed").value(true));
    }

    @Test
    void theResultIsAnnouncedForNotificationsAndReports() throws Exception {
        post(LENA, attempts, answers(quiz, 0, 1));

        assertThat(sent("AssessmentGraded")).singleElement().satisfies(event -> {
            assertThat(event.path("learnerId").asText()).isEqualTo(LENA_ID.toString());
            assertThat(event.path("courseId").asLong()).isEqualTo(JAVA);
            assertThat(event.path("assessmentTitle").asText()).isEqualTo("Quiz");
            assertThat(event.path("score").asText()).isEqualTo("100%");
            assertThat(event.path("passed").asBoolean()).isTrue();
            assertThat(event.path("attemptId").isIntegralNumber()).isTrue();
        });
    }

    @Test
    void everyQuestionMustBeAnsweredOnceWithItsOwnOption() throws Exception {
        JsonNode first = quiz.path("questions").path(0);
        JsonNode second = quiz.path("questions").path(1);
        long q1 = first.path("questionId").asLong();
        long q2 = second.path("questionId").asLong();
        long o1 = first.path("options").path(0).path("optionId").asLong();
        long o2 = second.path("options").path(0).path("optionId").asLong();

        post(LENA, attempts, answers(quiz, 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Answer every question before submitting (1 of 2 answered)."));
        for (List<Map<String, Long>> bad : List.of(
                List.<Map<String, Long>>of(),
                List.of(answer(q1, o1), answer(q1, o1)),        // the same question twice
                List.of(answer(q1, o1), answer(999_999, o2)),   // not in this quiz
                List.of(answer(q1, o2), answer(q2, o1)))) {     // options swapped
            post(LENA, attempts, Map.of("answers", bad)).andExpect(status().isBadRequest());
        }
        get(LENA, attempts).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void onlyEnrolledLearnersTakePublishedQuizzes() throws Exception {
        post(LEO, attempts, answers(quiz, 0, 1)).andExpect(status().isForbidden());
        post(TOM, attempts, answers(quiz, 0, 1)).andExpect(status().isForbidden());
        post(LENA, "/assessments/999/attempts", answers(quiz, 0, 1)).andExpect(status().isNotFound());

        patch(TOM, assessment(quiz) + "/status", Map.of("status", "ARCHIVED"));
        post(LENA, attempts, answers(quiz, 0, 1)).andExpect(status().isForbidden());
    }

    // ---- attempt limit ----

    @Test
    void theLimitCountsDownThenBlocks() throws Exception {
        patch(TOM, limit, Map.of("maxAttempts", 2)).andExpect(status().isNoContent());
        get(LENA, assessment(quiz))
                .andExpect(jsonPath("$.maxAttempts").value(2))
                .andExpect(jsonPath("$.attemptsLeft").value(2));

        post(LENA, attempts, answers(quiz, 1, 0)).andExpect(status().isCreated());
        post(LENA, attempts, answers(quiz, 1, 0)).andExpect(status().isCreated());

        post(LENA, attempts, answers(quiz, 0, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You've used all 2 attempts for this assessment."));
    }

    @Test
    void theLimitCanChangeAfterPeopleHaveTakenIt() throws Exception {
        post(LENA, attempts, answers(quiz, 1, 0));
        post(LENA, attempts, answers(quiz, 1, 0));

        patch(ADA, limit, Map.of("maxAttempts", 1)).andExpect(status().isNoContent());
        get(LENA, assessment(quiz)).andExpect(jsonPath("$.attemptsLeft").value(0));   // never negative

        patch(TOM, limit, Collections.singletonMap("maxAttempts", null)).andExpect(status().isNoContent());
        get(LENA, assessment(quiz)).andExpect(jsonPath("$.attemptsLeft").value(nullValue()));
        post(LENA, attempts, answers(quiz, 0, 1)).andExpect(status().isCreated());
    }

    @Test
    void theLimitIsOneToAHundredAndSetByTheTrainer() throws Exception {
        patch(TINA, limit, Map.of("maxAttempts", 3)).andExpect(status().isForbidden());
        patch(LENA, limit, Map.of("maxAttempts", 3)).andExpect(status().isForbidden());
        patch(TOM, limit, Map.of("maxAttempts", 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors", hasSize(1)));
        patch(TOM, limit, Map.of("maxAttempts", 101)).andExpect(status().isBadRequest());
    }

    // ---- history and review ----

    @Test
    void historyMarksTheBestAttempt() throws Exception {
        post(LENA, attempts, answers(quiz, 1, 0));
        post(LENA, attempts, answers(quiz, 0, 1));
        post(LENA, attempts, answers(quiz, 0, 1));   // a tie: the earlier one stays best

        get(LENA, attempts).andExpect(jsonPath("$[*].best", contains(false, true, false)));
    }

    @Test
    void learnersSeeTheirOwnHistoryAndTrainersSeeEveryones() throws Exception {
        post(LENA, attempts, answers(quiz, 0, 1));

        get(TOM, attempts).andExpect(jsonPath("$", hasSize(1)));
        get(TOM, attempts + "?learnerId=" + LENA_ID).andExpect(jsonPath("$", hasSize(1)));
        get(ADA, attempts + "?learnerId=" + LEO_ID).andExpect(jsonPath("$", hasSize(0)));
        get(LEO, attempts).andExpect(jsonPath("$", hasSize(0)));
        get(LEO, attempts + "?learnerId=" + LENA_ID).andExpect(status().isForbidden());
        get(TOM, attempts + "?learnerId=not-a-uuid").andExpect(status().isBadRequest());
    }

    @Test
    void reviewingAnAttemptShowsEachQuestion() throws Exception {
        long id = read(post(LENA, attempts, answers(quiz, 0, 0))).path("attemptId").asLong();
        JsonNode second = quiz.path("questions").path(1).path("options");

        get(LENA, "/attempts/" + id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseTitle").value("Java 101"))
                .andExpect(jsonPath("$.learnerName").value("Lena Learner"))
                .andExpect(jsonPath("$.correctCount").value(1))
                .andExpect(jsonPath("$.questions[*].correct", contains(true, false)))
                .andExpect(jsonPath("$.questions[1].selectedOptionId").value(second.path(0).path("optionId").asLong()))
                .andExpect(jsonPath("$.questions[1].correctOptionId").value(second.path(1).path("optionId").asLong()));
    }

    @Test
    void anAttemptIsPrivateToTheLearnerTheTrainerAndAdmins() throws Exception {
        String path = "/attempts/" + read(post(LENA, attempts, answers(quiz, 0, 1))).path("attemptId").asLong();
        get(TOM, path).andExpect(status().isOk());
        get(ADA, path).andExpect(status().isOk());
        get(LEO, path).andExpect(status().isForbidden());
        get(TINA, path).andExpect(status().isForbidden());
        get(LENA, "/attempts/999").andExpect(status().isNotFound());
    }
}
