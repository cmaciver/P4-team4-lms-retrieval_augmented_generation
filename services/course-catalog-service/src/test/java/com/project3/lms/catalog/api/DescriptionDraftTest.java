package com.project3.lms.catalog.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

@Import(DescriptionDraftTest.Model.class)
@TestPropertySource(properties = "app.ai.timeout=1s")
class DescriptionDraftTest extends ServiceTest {

    private static final String TINA = TestTokens.trainer(10);

    @Autowired
    Model model;

    @AfterEach
    void reset() {
        model.answer = prompt -> "ok";
        model.calls = 0;
    }

    @Test
    void aTrainerGetsADraftThatIsNotSaved() throws Exception {
        model.answer = prompt -> "  Learn Java step by step.  ";
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, "{\"notes\": \"for beginners\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(id))
                .andExpect(jsonPath("$.description").value("Learn Java step by step."));
        get("/api/v1/courses/" + id, TINA).andExpect(jsonPath("$.description").value("About Intro to Java"));
    }

    @Test
    void thePromptCarriesTheCourseAndTheNotes() throws Exception {
        StringBuilder seen = new StringBuilder();
        model.answer = prompt -> {
            seen.append(prompt.getContents());
            return "ok";
        };
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, "{\"notes\": \"for beginners\"}").andExpect(status().isOk());

        assertThat(seen.toString()).contains("Intro to Java", "Programming", "for beginners");
    }

    @Test
    void notesAreOptional() throws Exception {
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, null).andExpect(status().isOk());
    }

    @Test
    void notesCannotBeTooLong() throws Exception {
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, "{\"notes\": \"" + "x".repeat(2001) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("notes"));
    }

    @Test
    void anAdminCanDraftForAnyCourse() throws Exception {
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TestTokens.admin(1), null).andExpect(status().isOk());
    }

    @Test
    void anotherTrainerCannotDraftForThisCourse() throws Exception {
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TestTokens.trainer(11), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_COURSE_OWNER"));
        assertThat(model.calls).isZero();
    }

    @Test
    void aLearnerCannotDraft() throws Exception {
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TestTokens.learner(20), null).andExpect(status().isForbidden());
    }

    @Test
    void anUnknownCourseIsNotFound() throws Exception {
        call("POST", draft(999_999), TINA, null).andExpect(status().isNotFound());
    }

    @Test
    void aLongDraftIsCutToTheDescriptionLimit() throws Exception {
        model.answer = prompt -> "y".repeat(3000);
        long id = createCourse(TINA, "Intro to Java", "Programming");

        String body = call("POST", draft(id), TINA, null).andReturn().getResponse().getContentAsString();

        assertThat((String) com.jayway.jsonpath.JsonPath.read(body, "$.description")).hasSize(2000);
    }

    @Test
    void anEmptyAnswerIsAnError() throws Exception {
        model.answer = prompt -> "   ";
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
    }

    @Test
    void aFailingModelGivesServiceUnavailable() throws Exception {
        model.answer = prompt -> {
            throw new IllegalStateException("model down");
        };
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
    }

    @Test
    void aSlowModelTimesOut() throws Exception {
        model.answer = prompt -> {
            sleep(3000);
            return "too late";
        };
        long id = createCourse(TINA, "Intro to Java", "Programming");

        call("POST", draft(id), TINA, null).andExpect(status().isServiceUnavailable());
    }

    @Test
    @DirtiesContext
    void afterRepeatedFailuresTheModelIsLeftAlone() throws Exception {
        model.answer = prompt -> {
            throw new IllegalStateException("model down");
        };
        long id = createCourse(TINA, "Intro to Java", "Programming");
        for (int i = 0; i < 10; i++) {
            call("POST", draft(id), TINA, null);
        }
        int callsBefore = model.calls;

        call("POST", draft(id), TINA, null).andExpect(status().isServiceUnavailable());

        assertThat(model.calls).isEqualTo(callsBefore);
    }

    @Test
    void onlyFiveDraftsRunAtOnce() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        model.answer = prompt -> {
            await(release);
            return "ok";
        };
        long id = createCourse(TINA, "Intro to Java", "Programming");

        try (var pool = Executors.newFixedThreadPool(6)) {
            List<Future<Integer>> busy = java.util.stream.IntStream.range(0, 5)
                    .mapToObj(i -> pool.submit(() -> statusOf(id))).toList();
            for (int i = 0; i < 250 && model.calls < 5; i++) {
                Thread.sleep(20);
            }
            assertThat(statusOf(id)).isEqualTo(503);
            release.countDown();
            for (Future<Integer> f : busy) {
                assertThat(f.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            }
        }
    }

    private int statusOf(long id) throws Exception {
        return call("POST", draft(id), TINA, null).andReturn().getResponse().getStatus();
    }

    private static String draft(long id) {
        return "/api/v1/courses/" + id + "/description/ai-draft";
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Stub model with fixed answers. */
    @TestConfiguration
    static class Model implements ChatModel {

        volatile Function<Prompt, String> answer = prompt -> "ok";
        volatile int calls;

        @Override
        public ChatResponse call(Prompt prompt) {
            calls++;
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer.apply(prompt)))));
        }
    }
}
