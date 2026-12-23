package com.project3.lms;

import com.project3.lms.infrastructure.ai.LessonText;
import com.project3.lms.infrastructure.ai.LessonTextClient;
import com.project3.lms.infrastructure.ai.StubChatModel;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiUnavailableTest extends ServiceTest {

    @MockitoBean
    LessonTextClient lessons;

    @MockitoBean
    ChatModel model;

    @Test
    void aFailingModelIs503() throws Exception {
        when(lessons.fetch(anyLong(), anyString())).thenReturn(new LessonText(40L, JAVA, "Variables", "Text."));
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("model is down"));

        post(TOM, "/assessments/" + draftQuiz() + "/questions/ai-draft", Map.of("lessonId", 40))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
    }

    @Test
    void aReplyWithNoUsableQuestionsIs503() throws Exception {
        when(lessons.fetch(anyLong(), anyString())).thenReturn(new LessonText(40L, JAVA, "Variables", "Text."));
        when(model.call(any(Prompt.class))).thenReturn(reply("Sorry, I can't do that."));

        post(TOM, "/assessments/" + draftQuiz() + "/questions/ai-draft", Map.of("lessonId", 40))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void onlyTheFirst8000CharactersAreSent() throws Exception {
        when(lessons.fetch(anyLong(), anyString())).thenReturn(new LessonText(40L, JAVA, "Long", "x".repeat(9000)));
        when(model.call(any(Prompt.class))).thenReturn(reply(StubChatModel.REPLY));

        post(TOM, "/assessments/" + draftQuiz() + "/questions/ai-draft", Map.of("lessonId", 40))
                .andExpect(status().isOk());

        ArgumentCaptor<Prompt> sent = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(sent.capture());
        assertThat(sent.getValue().getUserMessage().getText()).contains("x".repeat(8000)).doesNotContain("x".repeat(8001));
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private long draftQuiz() throws Exception {
        Map<String, Object> quiz = quiz("Drafted");
        quiz.put("published", false);
        return read(post(TOM, "/courses/" + JAVA + "/assessments", quiz)).path("assessmentId").asLong();
    }
}
