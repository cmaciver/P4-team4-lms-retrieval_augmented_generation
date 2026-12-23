package com.syskan.lms.content.api;

import java.util.UUID;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.TestTokens;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentStatus;
import org.junit.jupiter.api.Test;

class ContentApiTests extends ApiTest {

    @Test
    void trainerBuildsACourseAndEveryoneSeesTheRightOutline() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        call(POST, "/api/v1/courses/" + courseId + "/modules", trainer, "{\"title\":\" Week 1 \",\"description\":\"Intro\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Week 1"))
                .andExpect(jsonPath("$.sequenceNo").value(1))
                .andExpect(jsonPath("$.lessons").isEmpty());
        long moduleId = module(courseId, "Week 2");
        call(POST, "/api/v1/modules/" + moduleId + "/lessons", trainer, """
                {"title":"Video","type":"VIDEO","resourceUrl":"https://video.test/1","durationMinutes":10}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resourceUrl").value("https://video.test/1"))
                .andExpect(jsonPath("$.required").value(true))
                .andExpect(jsonPath("$.courseId").value(courseId));
        textLesson(moduleId, "Reading", false);

        // Anyone: outline with locked lessons.
        call(GET, "/api/v1/courses/" + courseId + "/modules", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseTitle").value("Course " + courseId))
                .andExpect(jsonPath("$.canManage").value(false))
                .andExpect(jsonPath("$.enrolled").value(false))
                .andExpect(jsonPath("$.modules[1].lessons[0].locked").value(true))
                .andExpect(jsonPath("$.modules[1].lessons[0].resourceUrl").doesNotExist());

        // Enrolled learner: unlocked.
        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);
        call(GET, "/api/v1/courses/" + courseId + "/modules", learner, null)
                .andExpect(jsonPath("$.enrolled").value(true))
                .andExpect(jsonPath("$.modules[1].lessons[1].contentText").value("Hello"))
                .andExpect(jsonPath("$.modules[1].lessons[1].required").value(false));

        // Trainer: can manage.
        call(GET, "/api/v1/courses/" + courseId + "/modules", trainer, null)
                .andExpect(jsonPath("$.canManage").value(true))
                .andExpect(jsonPath("$.modules[0].description").value("Intro"));
    }

    @Test
    void draftCoursesAreHiddenFromEveryoneButTheirTrainerAndAdmins() throws Exception {
        long courseId = course(CourseStatus.DRAFT);

        call(GET, "/api/v1/courses/" + courseId + "/modules", learner, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
        call(GET, "/api/v1/courses/" + courseId + "/modules", trainer, null).andExpect(status().isOk());
        call(GET, "/api/v1/courses/" + courseId + "/modules", TestTokens.admin(UUID.randomUUID()), null)
                .andExpect(status().isOk());
        call(POST, "/api/v1/courses/" + courseId + "/modules", trainer, "{\"title\":\"Before publishing\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void unknownThingsAre404() throws Exception {
        call(GET, "/api/v1/courses/" + TestEvents.id() + "/modules", null, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").exists());
        call(GET, "/api/v1/lessons/" + TestEvents.id(), learner, null)
                .andExpect(jsonPath("$.code").value("LESSON_NOT_FOUND"));
        call(PUT, "/api/v1/modules/" + TestEvents.id(), trainer, "{\"title\":\"x\"}")
                .andExpect(jsonPath("$.code").value("MODULE_NOT_FOUND"));
    }

    @Test
    void onlyTheOwningTrainerOrAnAdminCanChangeContent() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        String otherTrainer = TestTokens.trainer(UUID.randomUUID());

        call(POST, "/api/v1/courses/" + courseId + "/modules", otherTrainer, "{\"title\":\"x\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_COURSE_OWNER"));
        call(POST, "/api/v1/courses/" + courseId + "/modules", learner, "{\"title\":\"x\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        call(POST, "/api/v1/courses/" + courseId + "/modules", null, "{\"title\":\"x\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        call(POST, "/api/v1/courses/" + courseId + "/modules", TestTokens.admin(UUID.randomUUID()), "{\"title\":\"x\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void lessonsOpenForEnrolledLearnersAndOwnersOnly() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lessonId = textLesson(module(courseId, "M"), "L", true);

        call(GET, "/api/v1/lessons/" + lessonId, learner, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ENROLLED"));
        enrol(learnerId, courseId, EnrolmentStatus.PENDING);
        call(GET, "/api/v1/lessons/" + lessonId, learner, null).andExpect(status().isForbidden());

        enrol(learnerId, courseId, EnrolmentStatus.COMPLETED);
        call(GET, "/api/v1/lessons/" + lessonId, learner, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.contentText").value("Hello"));
        call(GET, "/api/v1/lessons/" + lessonId, trainer, null).andExpect(status().isOk());
    }

    @Test
    void updateAndDelete() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long moduleId = module(courseId, "Old");
        long lessonId = textLesson(moduleId, "Old lesson", true);
        long otherLesson = textLesson(moduleId, "Other", true);

        call(PUT, "/api/v1/modules/" + moduleId, trainer, "{\"title\":\"New\"}")
                .andExpect(jsonPath("$.title").value("New"))
                .andExpect(jsonPath("$.lessons.length()").value(2));
        call(PUT, "/api/v1/lessons/" + lessonId, trainer, """
                {"title":"Now a link","type":"LINK","resourceUrl":"https://docs.test","contentText":"notes"}
                """)
                .andExpect(jsonPath("$.type").value("LINK"))
                .andExpect(jsonPath("$.contentText").value("notes"));

        call(DELETE, "/api/v1/lessons/" + lessonId, trainer, null).andExpect(status().isNoContent());
        call(GET, "/api/v1/lessons/" + lessonId, trainer, null).andExpect(status().isNotFound());

        call(DELETE, "/api/v1/modules/" + moduleId, trainer, null).andExpect(status().isNoContent());
        call(GET, "/api/v1/lessons/" + otherLesson, trainer, null).andExpect(status().isNotFound());
        call(GET, "/api/v1/courses/" + courseId + "/modules", trainer, null)
                .andExpect(jsonPath("$.modules").isEmpty());
    }

    @Test
    void reorderModulesAndLessons() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long a = module(courseId, "A");
        long b = module(courseId, "B");
        long c = module(courseId, "C");
        long l1 = textLesson(c, "1", true);
        long l2 = textLesson(c, "2", true);

        call(PUT, "/api/v1/courses/" + courseId + "/modules/order", trainer,
                "{\"ids\":[" + c + "," + a + "," + b + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(c))
                .andExpect(jsonPath("$[0].sequenceNo").value(1))
                .andExpect(jsonPath("$[0].lessons.length()").value(2))
                .andExpect(jsonPath("$[2].id").value(b))
                .andExpect(jsonPath("$[2].sequenceNo").value(3));
        call(PUT, "/api/v1/modules/" + c + "/lessons/order", trainer, "{\"ids\":[" + l2 + "," + l1 + "]}")
                .andExpect(jsonPath("$[0].id").value(l2))
                .andExpect(jsonPath("$[0].sequenceNo").value(1));
        call(GET, "/api/v1/courses/" + courseId + "/modules", trainer, null)
                .andExpect(jsonPath("$.modules[0].title").value("C"))
                .andExpect(jsonPath("$.modules[0].lessons[0].title").value("2"));

        call(PUT, "/api/v1/courses/" + courseId + "/modules/order", trainer, "{\"ids\":[" + a + "," + b + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER"));
        call(PUT, "/api/v1/modules/" + c + "/lessons/order", trainer, "{\"ids\":[" + l1 + "," + l1 + "]}")
                .andExpect(jsonPath("$.code").value("INVALID_ORDER"));
    }

    @Test
    void badRequestsAreExplained() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long moduleId = module(courseId, "M");
        String lessons = "/api/v1/modules/" + moduleId + "/lessons";

        call(POST, "/api/v1/courses/" + courseId + "/modules", trainer, "{\"title\":\" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("title"));
        call(POST, lessons, trainer, "{\"title\":\"v\",\"type\":\"VIDEO\"}")
                .andExpect(jsonPath("$.code").value("INVALID_LESSON"));
        call(POST, lessons, trainer, "{\"title\":\"v\",\"type\":\"VIDEO\",\"resourceUrl\":\"https://x.test\"}")
                .andExpect(status().isCreated());
        call(POST, lessons, trainer, "{\"title\":\"t\",\"type\":\"TEXT\"}")
                .andExpect(jsonPath("$.code").value("INVALID_LESSON"));
        call(POST, lessons, trainer, "{\"title\":\"t\",\"type\":\"TEXT\",\"contentText\":\"  \"}")
                .andExpect(jsonPath("$.code").value("INVALID_LESSON"));
        call(POST, lessons, trainer, "{\"title\":\"d\",\"type\":\"DOCUMENT\",\"resourceUrl\":\"ftp://x\"}")
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("resourceUrl"));
        call(POST, lessons, trainer, "{not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        call(GET, "/api/v1/lessons/abc", trainer, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        call(PATCH, "/api/v1/lessons/1", trainer, null)
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}
