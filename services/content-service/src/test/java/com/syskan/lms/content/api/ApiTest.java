package com.syskan.lms.content.api;

import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.jayway.jsonpath.JsonPath;
import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.TestTokens;
import com.syskan.lms.content.domain.CourseRef;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentRef;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.infrastructure.persistence.CourseRefRepository;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Calls the real HTTP endpoints with real login tokens. Each test makes its own course and users. */
abstract class ApiTest extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CourseRefRepository courses;
    @Autowired EnrolmentRefRepository enrolments;

    final UUID trainerId = UUID.randomUUID();
    final UUID learnerId = UUID.randomUUID();
    final String trainer = TestTokens.trainer(trainerId);
    final String learner = TestTokens.learner(learnerId);

    /** A course content-service knows about (as if course.events said so). */
    long course(CourseStatus status) {
        long courseId = TestEvents.id();
        courses.save(CourseRef.create(courseId, trainerId, "Course " + courseId, status, Instant.now()));
        return courseId;
    }

    void enrol(UUID learner, long courseId, EnrolmentStatus status) {
        enrolments.save(EnrolmentRef.create(EnrolmentRefId.of(courseId, learner), status, Instant.now()));
    }

    ResultActions call(HttpMethod method, String path, String token, String body) throws Exception {
        MockHttpServletRequestBuilder req = request(method, path);
        if (token != null) {
            req.header("Authorization", TestTokens.bearer(token));
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    long module(long courseId, String title) throws Exception {
        return id(call(HttpMethod.POST, "/api/v1/courses/" + courseId + "/modules", trainer,
                "{\"title\":\"" + title + "\"}"));
    }

    long textLesson(long moduleId, String title, boolean required) throws Exception {
        return id(call(HttpMethod.POST, "/api/v1/modules/" + moduleId + "/lessons", trainer,
                "{\"title\":\"" + title + "\",\"type\":\"TEXT\",\"contentText\":\" Hello \",\"required\":" + required
                        + "}"));
    }
}
