package com.project3.lms.infrastructure.ai;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "stub")
public class StubChatModel implements ChatModel {

    public static final String REPLY = """
            {"questions": [
              {"text": "Which statement matches the lesson?",
               "options": [{"text": "The one the lesson explains", "correct": true},
                           {"text": "The opposite of it", "correct": false},
                           {"text": "Something the lesson never mentions", "correct": false}]},
              {"text": "What is the main idea of the lesson?",
               "options": [{"text": "An unrelated topic", "correct": false},
                           {"text": "The lesson's own topic", "correct": true},
                           {"text": "None of these", "correct": false}]}
            ]}
            """;

    @Override
    public ChatResponse call(Prompt prompt) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(REPLY))));
    }
}
