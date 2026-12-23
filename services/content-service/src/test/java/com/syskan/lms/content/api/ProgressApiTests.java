package com.syskan.lms.content.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

class ProgressApiTests extends ApiTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void completingEveryRequiredLessonCompletesTheCourseOnce() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long moduleId = module(courseId, "M");
        long first = textLesson(moduleId, "1", true);
        long second = textLesson(moduleId, "2", true);
        long optional = textLesson(moduleId, "3", false);
        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);

        progress(first, "IN_PROGRESS")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.percent").value(0))
                .andExpect(jsonPath("$.resumeLessonId").value(first));
        progress(first, "COMPLETED")
                .andExpect(jsonPath("$.percent").value(50))
                .andExpect(jsonPath("$.completedRequiredLessons").value(1))
                .andExpect(jsonPath("$.resumeLessonId").value(second))
                .andExpect(jsonPath("$.lessons[0].completedAt").exists());
        progress(second, "COMPLETED")
                .andExpect(jsonPath("$.percent").value(100))
                .andExpect(jsonPath("$.requiredLessons").value(2))
                .andExpect(jsonPath("$.completed").value(true));
        progress(optional, "COMPLETED").andExpect(jsonPath("$.completed").value(true));
        progress(second, "COMPLETED");   // again: nothing new happens

        assertThat(sent("LessonCompleted")).hasSize(3);
        assertThat(jdbc.queryForList("""
                SELECT JSON_EXTRACT(payload, '$.payload.completionPercent') FROM outbox_event
                WHERE message_key = ? AND event_type = 'LessonCompleted' ORDER BY created_at
                """, Integer.class, String.valueOf(learnerId))).containsExactly(50, 100, 100);
        assertThat(sent("CourseCompleted")).hasSize(1);

        call(GET, "/api/v1/courses/" + courseId + "/progress", learner, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.percent").value(100))
                .andExpect(jsonPath("$.lessons.length()").value(3));
    }

    @Test
    void completingTheCourseTwiceSendsOneCourseCompleted() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lesson = textLesson(module(courseId, "M"), "1", true);
        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);
        progress(lesson, "COMPLETED");
        enrol(learnerId, courseId, EnrolmentStatus.COMPLETED);

        progress(lesson, "IN_PROGRESS").andExpect(jsonPath("$.completed").value(false));
        progress(lesson, "COMPLETED").andExpect(jsonPath("$.completed").value(true));

        assertThat(sent("LessonCompleted")).hasSize(2);
        assertThat(sent("CourseCompleted")).hasSize(1);
    }

    @Test
    void goingBackToNotStartedClearsTheLesson() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lesson = textLesson(module(courseId, "M"), "1", true);
        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);
        progress(lesson, "COMPLETED");

        progress(lesson, "NOT_STARTED")
                .andExpect(jsonPath("$.percent").value(0))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.lessons[0].completedAt").doesNotExist());
    }

    @Test
    void courseWithOnlyOptionalLessonsIsNeverComplete() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lesson = textLesson(module(courseId, "M"), "1", false);
        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);

        progress(lesson, "COMPLETED")
                .andExpect(jsonPath("$.percent").value(0))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.resumeLessonId").doesNotExist());
        assertThat(sent("CourseCompleted")).isEmpty();
    }

    @Test
    void onlyEnrolledLearnersTrackProgress() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lesson = textLesson(module(courseId, "M"), "1", true);

        progress(lesson, "COMPLETED")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ENROLLED"));
        call(GET, "/api/v1/courses/" + courseId + "/progress", learner, null).andExpect(status().isForbidden());
        enrol(learnerId, courseId, EnrolmentStatus.CANCELLED);
        progress(lesson, "COMPLETED").andExpect(status().isForbidden());
        call(PUT, "/api/v1/lessons/" + lesson + "/progress", learner, "{}")
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private ResultActions progress(long lessonId, String status) throws Exception {
        return call(PUT, "/api/v1/lessons/" + lessonId + "/progress", learner, "{\"status\":\"" + status + "\"}");
    }

    private List<String> sent(String eventType) {
        return jdbc.queryForList("SELECT id FROM outbox_event WHERE message_key = ? AND event_type = ?",
                String.class, String.valueOf(learnerId), eventType);
    }
}
