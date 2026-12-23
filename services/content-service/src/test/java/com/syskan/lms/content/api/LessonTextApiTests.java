package com.syskan.lms.content.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.TestTokens;
import com.syskan.lms.content.domain.CourseStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** GET /lessons/{id}/text: what enrollment-assessment-service reads for AI quiz drafting. */
class LessonTextApiTests extends ApiTest {

    @Test
    void theCoursesTrainerGetsTheLessonText() throws Exception {
        long lessonId = textLesson(module(course(CourseStatus.PUBLISHED), "M"), "Intro", true);

        call(GET, "/api/v1/lessons/" + lessonId + "/text", trainer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").value(lessonId))
                .andExpect(jsonPath("$.title").value("Intro"))
                .andExpect(jsonPath("$.type").value("TEXT"))
                .andExpect(jsonPath("$.text").value("Hello"))
                .andExpect(jsonPath("$.length").value(5))
                .andExpect(jsonPath("$.truncated").value(false));
        call(GET, "/api/v1/lessons/" + lessonId + "/text", TestTokens.admin(UUID.randomUUID()), null)
                .andExpect(status().isOk());
    }

    @Test
    void longTextIsCutTo8000CharactersWithoutBreakingAnEmoji() throws Exception {
        long moduleId = module(course(CourseStatus.PUBLISHED), "M");
        String body = "a".repeat(7999) + "😀" + "b".repeat(500);   // the emoji straddles the limit
        long lessonId = lesson(moduleId, "{\"title\":\"Long\",\"type\":\"TEXT\",\"contentText\":\"" + body + "\"}");

        String json = call(GET, "/api/v1/lessons/" + lessonId + "/text", trainer, null)
                .andExpect(jsonPath("$.truncated").value(true))
                .andReturn().getResponse().getContentAsString();

        String text = JsonPath.read(json, "$.text");
        assertThat(text).hasSize(7999).isEqualTo("a".repeat(7999));
    }

    @Test
    void videoLessonsUseTheirDescription() throws Exception {
        long moduleId = module(course(CourseStatus.PUBLISHED), "M");
        long withDescription = lesson(moduleId, """
                {"title":"V","type":"VIDEO","resourceUrl":"https://v.test","description":"  Recursion basics  "}
                """);
        long withoutText = lesson(moduleId, "{\"title\":\"W\",\"type\":\"VIDEO\",\"resourceUrl\":\"https://v.test\"}");

        call(GET, "/api/v1/lessons/" + withDescription + "/text", trainer, null)
                .andExpect(jsonPath("$.text").value("Recursion basics"));
        call(GET, "/api/v1/lessons/" + withoutText + "/text", trainer, null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NO_LESSON_TEXT"));
    }

    @Test
    void onlyTheCoursesTrainerOrAnAdmin() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lessonId = textLesson(module(courseId, "M"), "L", true);

        call(GET, "/api/v1/lessons/" + lessonId + "/text", TestTokens.trainer(UUID.randomUUID()), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_COURSE_OWNER"));
        call(GET, "/api/v1/lessons/" + lessonId + "/text", learner, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        call(GET, "/api/v1/lessons/" + lessonId + "/text", null, null).andExpect(status().isUnauthorized());
        call(GET, "/api/v1/lessons/" + TestEvents.id() + "/text", trainer, null)
                .andExpect(jsonPath("$.code").value("LESSON_NOT_FOUND"));
        call(GET, "/content/lessons/" + lessonId + "/text", trainer, null).andExpect(status().isOk());
    }

    private long lesson(long moduleId, String body) throws Exception {
        return id(call(POST, "/api/v1/modules/" + moduleId + "/lessons", trainer, body));
    }
}
