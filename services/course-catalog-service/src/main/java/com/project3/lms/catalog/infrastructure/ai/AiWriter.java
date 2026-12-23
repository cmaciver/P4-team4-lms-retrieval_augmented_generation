package com.project3.lms.catalog.infrastructure.ai;

import java.util.concurrent.Semaphore;

import com.project3.lms.catalog.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

/** Calls the chat model behind a breaker. */
@Component
public class AiWriter {

    static final int MAX_AT_ONCE = 5;

    private static final Logger log = LoggerFactory.getLogger(AiWriter.class);

    private final ChatClient chat;
    private final CircuitBreaker breaker;
    private final Semaphore slots = new Semaphore(MAX_AT_ONCE);

    AiWriter(ObjectProvider<ChatModel> model, CircuitBreakerFactory<?, ?> breakers) {
        ChatModel found = model.getIfAvailable();
        this.chat = found == null ? null : ChatClient.create(found);
        this.breaker = breakers.create("ai");
    }

    public String write(String instructions, String request) {
        if (chat == null || !slots.tryAcquire()) {
            throw unavailable();
        }
        try {
            String text = breaker.run(() -> chat.prompt().system(instructions).user(request).call().content(), e -> {
                log.warn("AI call failed: {}", e.toString());
                return null;
            });
            if (text == null || text.isBlank()) {
                throw unavailable();
            }
            // log lengths only
            log.info("AI draft promptChars={} replyChars={}", request.length(), text.length());
            return text;
        } finally {
            slots.release();
        }
    }

    private static ApiException unavailable() {
        return ApiException.unavailable("AI_UNAVAILABLE", "AI drafting is not available right now. Try again later.");
    }
}
