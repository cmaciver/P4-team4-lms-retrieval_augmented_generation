package com.project3.lms.catalog.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import com.project3.lms.catalog.domain.Category;
import com.project3.lms.catalog.infrastructure.CategoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class SimultaneousEditTest extends ServiceTest {

    @MockitoSpyBean
    CategoryRepository categories;

    @Test
    void theSecondOfTwoSimultaneousEditsIsToldToReload() throws Exception {
        String tina = TestTokens.trainer(10);
        long id = createCourse(tina, "Java", "Programming");
        Category programming = categories.findByNameIgnoreCase("Programming");
        // someone else saves first
        doAnswer(call -> {
            Thread.ofPlatform().start(() -> jdbc.update("update course set version = version + 1 where id = ?", id)).join();
            return programming;
        }).when(categories).findByNameIgnoreCase(any());

        call("PUT", "/api/v1/courses/" + id, tina, course("Java 25", "Backend"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHANGED_BY_SOMEONE_ELSE"));
    }
}
