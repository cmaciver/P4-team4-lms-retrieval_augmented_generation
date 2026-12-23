package com.project3.lms.infrastructure.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QuizDrafterTest {

    @Test
    void readsJsonInsideACodeFence() {
        String reply = "```json\n" + StubChatModel.REPLY + "\n```";

        assertThat(QuizDrafter.parse(reply, 5)).hasSize(2);
    }

    @Test
    void stopsAtTheCount() {
        assertThat(QuizDrafter.parse(StubChatModel.REPLY, 1)).hasSize(1);
    }

    @Test
    void dropsQuestionsWithoutExactlyOneCorrectOption() {
        String reply = """
                {"questions": [
                  {"text": "Two right?", "options": [{"text": "a", "correct": true}, {"text": "b", "correct": true}]},
                  {"text": "None right?", "options": [{"text": "a"}, {"text": "b"}]},
                  {"text": "One option?", "options": [{"text": "a", "correct": true}]},
                  {"text": "", "options": [{"text": "a", "correct": true}, {"text": "b"}]},
                  {"text": "Fine", "options": [{"text": "a", "correct": true}, {"text": " "}, {"text": "b"}]}
                ]}
                """;

        assertThat(QuizDrafter.parse(reply, 5)).singleElement()
                .satisfies(question -> assertThat(question.options()).hasSize(2));
    }

    @Test
    void notJsonGivesNothing() {
        assertThat(QuizDrafter.parse("Sorry, I can't help with that.", 5)).isEmpty();
        assertThat(QuizDrafter.parse("{broken", 5)).isEmpty();
        assertThat(QuizDrafter.parse(null, 5)).isEmpty();
    }

    @Test
    void dropsTextThatDoesNotFitTheColumns() {
        String longOption = "o".repeat(101);
        String longQuestion = "q".repeat(501);
        String reply = "{\"questions\": ["
                + "{\"text\": \"" + longQuestion + "\", \"options\": [{\"text\": \"a\", \"correct\": true}, {\"text\": \"b\"}]},"
                + "{\"text\": \"Ok\", \"options\": [{\"text\": \"" + longOption + "\", \"correct\": true}, {\"text\": \"b\"}, {\"text\": \"c\", \"correct\": true}]}"
                + "]}";

        assertThat(QuizDrafter.parse(reply, 5)).singleElement()
                .satisfies(question -> assertThat(question.options()).hasSize(2));
    }

    @Test
    void dropsQuestionsWithTooManyOptions() {
        StringBuilder options = new StringBuilder("{\"text\": \"right\", \"correct\": true}");
        for (int i = 0; i < 6; i++) {
            options.append(", {\"text\": \"wrong ").append(i).append("\"}");
        }

        assertThat(QuizDrafter.parse("{\"questions\": [{\"text\": \"Many\", \"options\": [" + options + "]}]}", 5))
                .isEmpty();
    }
}
