package com.project3.lms.infrastructure.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.application.dto.request.AssessmentRequest.OptionRequest;
import com.project3.lms.application.dto.request.AssessmentRequest.QuestionRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component
public class QuizDrafter {

    static final int MAX_TEXT = 8000;

    private static final Logger log = LoggerFactory.getLogger(QuizDrafter.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String INSTRUCTIONS = """
            You write multiple choice quiz questions for a corporate training course.
            Use only facts from the lesson you are given.
            Every question has 3 or 4 options and exactly one correct option.
            Reply with JSON only, in this shape:
            {"questions": [{"text": "...", "options": [{"text": "...", "correct": true}, {"text": "...", "correct": false}]}]}
            """;

    private final ChatClient chat;
    private final CircuitBreaker breaker;

    public QuizDrafter(ChatClient.Builder chat, CircuitBreakerFactory<?, ?> breakers) {
        this.chat = chat.build();
        this.breaker = breakers.create("llm");
    }

    public List<QuestionRequest> draft(String lessonTitle, String lessonText, int count) {
        String text = lessonText.length() > MAX_TEXT ? lessonText.substring(0, MAX_TEXT) : lessonText;
        String reply = breaker.run(() -> chat.prompt()
                .system(INSTRUCTIONS)
                .user("Write " + count + " questions about this lesson.\n\nTitle: " + lessonTitle + "\n\n" + text)
                .call()
                .content(), failure -> {
            throw new AiUnavailableException();
        });

        List<QuestionRequest> questions = parse(reply, count);
        log.info("AI drafted {} questions from {} characters of lesson text (md5 {})", questions.size(),
                text.length(), DigestUtils.md5DigestAsHex(text.getBytes(StandardCharsets.UTF_8)));
        if (questions.isEmpty()) {
            throw new AiUnavailableException();
        }
        return questions;
    }

    static List<QuestionRequest> parse(String reply, int count) {
        List<QuestionRequest> questions = new ArrayList<>();
        JsonNode root;
        try {
            String body = reply == null ? "" : reply.strip();
            int start = body.indexOf('{');
            int end = body.lastIndexOf('}');
            root = JSON.readTree(start < 0 || end < start ? "{}" : body.substring(start, end + 1));
        } catch (Exception notJson) {
            return questions;
        }
        for (JsonNode question : root.path("questions")) {
            String questionText = question.path("text").asText("").strip();
            List<OptionRequest> options = new ArrayList<>();
            for (JsonNode option : question.path("options")) {
                String optionText = option.path("text").asText("").strip();
                if (!optionText.isEmpty() && optionText.length() <= 100) {
                    options.add(new OptionRequest(optionText, option.path("correct").asBoolean(false)));
                }
            }
            long correct = options.stream().filter(OptionRequest::correct).count();
            if (!questionText.isEmpty() && questionText.length() <= 500
                    && options.size() >= 2 && options.size() <= 6 && correct == 1) {
                questions.add(new QuestionRequest(questionText, options));
            }
            if (questions.size() == count) {
                break;
            }
        }
        return questions;
    }
}
