package com.project3.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.project3.lms.infrastructure.ai.LessonText;
import com.project3.lms.infrastructure.ai.LessonTextClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiDraftTest extends ServiceTest {

    static final long LESSON = 40;

    @MockitoBean
    LessonTextClient lessons;

    @BeforeEach
    void lessonInJava() {
        when(lessons.fetch(eq(LESSON), anyString()))
                .thenReturn(new LessonText(LESSON, JAVA, "Variables", "A variable stores a value."));
    }

    @Test
    void draftsAreAddedToADraftAssessment() throws Exception {
        long id = draftQuiz();

        JsonNode quiz = read(post(TOM, "/assessments/" + id + "/questions/ai-draft",
                Map.of("lessonId", LESSON, "count", 2)).andExpect(status().isOk()));

        assertThat(quiz.path("questions")).hasSize(4);
        assertThat(quiz.path("questions").path(2).path("source").asText()).isEqualTo("AI_DRAFT");
        assertThat(quiz.path("questions").path(0).path("source").asText()).isEqualTo("MANUAL");
        assertThat(quiz.path("status").asText()).isEqualTo("DRAFT");
    }

    @Test
    void countLimitsTheDrafts() throws Exception {
        long id = draftQuiz();

        post(TOM, "/assessments/" + id + "/questions/ai-draft", Map.of("lessonId", LESSON, "count", 1))
                .andExpect(jsonPath("$.questions.length()").value(3));
    }

    @Test
    void onlyDraftAssessmentsTakeDrafts() throws Exception {
        long id = savedQuiz("Live").path("assessmentId").asLong();

        post(TOM, "/assessments/" + id + "/questions/ai-draft", Map.of("lessonId", LESSON))
                .andExpect(status().isConflict());
    }

    @Test
    void theLessonMustBeInTheSameCourse() throws Exception {
        long id = draftQuiz();
        when(lessons.fetch(eq(41L), anyString()))
                .thenReturn(new LessonText(41L, DRAFT, "Elsewhere", "Some text."));

        post(TOM, "/assessments/" + id + "/questions/ai-draft", Map.of("lessonId", 41))
                .andExpect(status().isBadRequest());
    }

    @Test
    void learnersAndOtherTrainersCannotDraft() throws Exception {
        long id = draftQuiz();

        post(LENA, "/assessments/" + id + "/questions/ai-draft", Map.of("lessonId", LESSON))
                .andExpect(status().isForbidden());
        post(TINA, "/assessments/" + id + "/questions/ai-draft", Map.of("lessonId", LESSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void aLessonIsRequired() throws Exception {
        long id = draftQuiz();

        post(TOM, "/assessments/" + id + "/questions/ai-draft", Map.of("count", 3))
                .andExpect(status().isBadRequest());
    }

    private long draftQuiz() throws Exception {
        Map<String, Object> quiz = quiz("Drafted");
        quiz.put("published", false);
        return read(post(TOM, "/courses/" + JAVA + "/assessments", quiz)).path("assessmentId").asLong();
    }
}
