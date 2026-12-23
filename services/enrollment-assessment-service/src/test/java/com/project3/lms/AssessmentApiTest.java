package com.project3.lms;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Building and reading quizzes. Ported from P2's AssessmentApiTest. */
class AssessmentApiTest extends ServiceTest {

    private static final String QUIZZES = "/courses/" + JAVA + "/assessments";

    // ---- building ----

    @Test
    void aNewQuizIsPublishedByDefault() throws Exception {
        Map<String, Object> quiz = quiz("Week 1");
        quiz.put("description", "  ");
        post(TOM, QUIZZES, quiz)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Week 1"))
                .andExpect(jsonPath("$.description").value(nullValue()))
                .andExpect(jsonPath("$.courseTitle").value("Java 101"))
                .andExpect(jsonPath("$.moduleId").value(MODULE))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.questions[*].text", contains("Pick A", "Pick B")))
                .andExpect(jsonPath("$.questions[0].options[0].correct").value(true));
    }

    @Test
    void onlyTheCoursesTrainerOrAnAdminBuildsQuizzes() throws Exception {
        post(TINA, QUIZZES, quiz("Quiz")).andExpect(status().isForbidden());
        post(LENA, QUIZZES, quiz("Quiz")).andExpect(status().isForbidden());
        post(ADA, QUIZZES, quiz("Quiz")).andExpect(status().isCreated());
        post(TOM, "/courses/999/assessments", quiz("Quiz")).andExpect(status().isNotFound());
    }

    @Test
    void titlesAreUniqueInACourse() throws Exception {
        savedQuiz("Quiz");
        post(TOM, QUIZZES, quiz("quiz")).andExpect(status().isConflict());
        post(TOM, "/courses/" + DRAFT + "/assessments", quiz("Quiz")).andExpect(status().isCreated());
    }

    @Test
    void everyQuestionNeedsExactlyOneRightAnswer() throws Exception {
        for (boolean both : new boolean[]{true, false}) {
            Map<String, Object> quiz = quiz("Quiz");
            quiz.put("questions", List.of(question("Hm", both, both)));
            post(TOM, QUIZZES, quiz)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Question 1 must have exactly one correct option."));
        }
    }

    @Test
    void invalidFieldsAreListedTheWayTheFrontendReadsThem() throws Exception {
        post(TOM, QUIZZES, Map.of("title", "", "moduleId", MODULE, "passScore", 150, "questions", List.of()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("title", "passScore", "questions")));
    }

    @Test
    void savingWithAnIdReplacesTheQuestionsAndCanMoveModule() throws Exception {
        JsonNode saved = savedQuiz("Quiz");
        Map<String, Object> edited = quiz("Quiz v2");
        edited.put("assessmentId", saved.path("assessmentId").asLong());
        edited.put("moduleId", 6);
        edited.put("questions", List.of(question("Only one now", true, false)));

        post(TOM, QUIZZES, edited)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assessmentId").value(saved.path("assessmentId").asLong()))
                .andExpect(jsonPath("$.moduleId").value(6))
                .andExpect(jsonPath("$.questions[*].text", contains("Only one now")));
        post(TOM, "/courses/" + DRAFT + "/assessments", edited).andExpect(status().isNotFound());
    }

    @Test
    void questionsAreLockedOnceSomeoneHasTakenIt() throws Exception {
        JsonNode saved = savedQuiz("Quiz");
        enrolled(LENA, JAVA);
        post(LENA, assessment(saved) + "/attempts", answers(saved, 0, 1)).andExpect(status().isCreated());

        Map<String, Object> edited = quiz("Quiz");
        edited.put("assessmentId", saved.path("assessmentId").asLong());
        post(TOM, QUIZZES, edited).andExpect(status().isConflict());
    }

    @Test
    void anArchivedQuizStaysArchived() throws Exception {
        JsonNode saved = savedQuiz("Quiz");
        String path = assessment(saved) + "/status";
        patch(TINA, path, Map.of("status", "ARCHIVED")).andExpect(status().isForbidden());
        patch(TOM, path, Map.of("status", "DRAFT")).andExpect(status().isConflict());
        patch(TOM, path, Map.of("status", "ARCHIVED")).andExpect(status().isOk());
        patch(TOM, path, Map.of("status", "PUBLISHED")).andExpect(status().isConflict());

        Map<String, Object> edited = quiz("Quiz");
        edited.put("assessmentId", saved.path("assessmentId").asLong());
        post(TOM, QUIZZES, edited).andExpect(status().isConflict());
    }

    // ---- reading ----

    @Test
    void learnersSeePublishedQuizzesAndTrainersSeeAll() throws Exception {
        savedQuiz("Quiz");
        Map<String, Object> draft = quiz("Not ready");
        draft.put("published", false);
        JsonNode notReady = read(post(TOM, QUIZZES, draft));
        enrolled(LENA, JAVA);

        get(LENA, QUIZZES)
                .andExpect(jsonPath("$[*].title", contains("Quiz")))
                .andExpect(jsonPath("$[0].questionCount").value(2))
                .andExpect(jsonPath("$[0].attemptCount").value(0))
                .andExpect(jsonPath("$[0].bestScore").value(nullValue()))
                .andExpect(jsonPath("$[0].attemptsLeft").value(nullValue()));
        get(TOM, QUIZZES).andExpect(jsonPath("$[*].title", contains("Quiz", "Not ready")));
        get(LENA, assessment(notReady)).andExpect(status().isForbidden());
    }

    @Test
    void youMustBeEnrolledToSeeQuizzes() throws Exception {
        JsonNode saved = savedQuiz("Quiz");
        get(LEO, QUIZZES).andExpect(status().isForbidden());
        get(LEO, assessment(saved)).andExpect(status().isForbidden());

        post(LEO, "/courses/" + JAVA + "/enrollments", null);   // waiting for approval doesn't count
        get(LEO, QUIZZES).andExpect(status().isForbidden());
    }

    @Test
    void theRightAnswersAreOnlyForTheTrainer() throws Exception {
        JsonNode saved = savedQuiz("Quiz");
        enrolled(LENA, JAVA);
        get(LENA, assessment(saved))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[*].options[*].correct", everyItem(nullValue())));
        get(TOM, assessment(saved)).andExpect(jsonPath("$.questions[0].options[0].correct").value(true));
    }

    @Test
    void whatDoesntExistIs404() throws Exception {
        get(TOM, "/courses/999/assessments").andExpect(status().isNotFound());
        get(TOM, "/assessments/999").andExpect(status().isNotFound());
        patch(TOM, "/assessments/999/attempt-limit", Map.of("maxAttempts", 3)).andExpect(status().isNotFound());
    }
}
