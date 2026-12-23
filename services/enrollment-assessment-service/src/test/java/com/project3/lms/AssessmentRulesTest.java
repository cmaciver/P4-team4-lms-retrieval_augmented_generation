package com.project3.lms;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AssessmentRulesTest extends ServiceTest {

    @Test
    void aBlankDescriptionIsStoredAsNone() throws Exception {
        Map<String, Object> quiz = quiz("Blank");
        quiz.put("description", "   ");

        post(TOM, "/courses/" + JAVA + "/assessments", quiz).andExpect(jsonPath("$.description").doesNotExist());
    }

    @Test
    void settingTheSameStatusChangesNothing() throws Exception {
        long id = savedQuiz("Same").path("assessmentId").asLong();

        patch(TOM, "/assessments/" + id + "/status", Map.of("status", "PUBLISHED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void aQuizCanMoveToAnotherModule() throws Exception {
        JsonNode saved = savedQuiz("Mover");
        Map<String, Object> moved = quiz("Mover");
        moved.put("assessmentId", saved.path("assessmentId").asLong());
        moved.put("moduleId", MODULE + 1);

        post(TOM, "/courses/" + JAVA + "/assessments", moved)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moduleId").value(MODULE + 1));
    }

    @Test
    void replacingInTheSameModuleKeepsItsPlace() throws Exception {
        JsonNode saved = savedQuiz("Stayer");
        Map<String, Object> again = quiz("Stayer");
        again.put("assessmentId", saved.path("assessmentId").asLong());

        post(TOM, "/courses/" + JAVA + "/assessments", again)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moduleId").value(MODULE));
    }

    @Test
    void aLearnerCanAskForTheirOwnAttemptsById() throws Exception {
        long id = savedQuiz("Mine").path("assessmentId").asLong();
        enrolled(LENA, JAVA);

        get(LENA, "/assessments/" + id + "/attempts?learnerId=" + LENA_ID).andExpect(status().isOk());
    }
}
