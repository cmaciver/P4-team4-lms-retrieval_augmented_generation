package com.syskan.lms.content.api;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentStatus;
import org.junit.jupiter.api.Test;

class SheetPathTests extends ApiTest {

    @Test
    void theApiSheetPathsWorkToo() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long a = module(courseId, "A");
        long b = module(courseId, "B");
        long l1 = textLesson(b, "1", true);
        long l2 = textLesson(b, "2", true);

        call(PATCH, "/api/v1/courses/" + courseId + "/modules/reorder", trainer, "{\"ids\":[" + b + "," + a + "]}")
                .andExpect(status().isOk());
        call(PATCH, "/api/v1/modules/" + b + "/lessons/reorder", trainer, "{\"ids\":[" + l2 + "," + l1 + "]}")
                .andExpect(status().isOk());
        call(GET, "/api/v1/courses/" + courseId + "/content", trainer, null)
                .andExpect(jsonPath("$.modules[0].title").value("B"))
                .andExpect(jsonPath("$.modules[0].lessons[0].title").value("2"));

        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);
        call(POST, "/api/v1/lessons/" + l1 + "/progress", learner, "{\"status\":\"COMPLETED\"}")
                .andExpect(status().isOk());
    }
}
