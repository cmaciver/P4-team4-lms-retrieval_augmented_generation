package com.project3.lms.catalog.api;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.Test;

class NoAiConfiguredTest extends ServiceTest {

    @Test
    void draftingSaysTheAiIsUnavailable() throws Exception {
        String tina = TestTokens.trainer(10);
        long id = createCourse(tina, "Intro to Java", "Programming");

        call("POST", "/api/v1/courses/" + id + "/description/ai-draft", tina, null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
    }
}
