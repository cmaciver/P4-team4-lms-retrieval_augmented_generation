package com.syskan.lms.content.infrastructure.messaging;

import com.syskan.lms.content.application.ProgressInitialization;
import com.syskan.lms.content.domain.event.Topics;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Optional saga step: reads progress.commands from the enrollment saga.
 * Only exists when app.saga.initialize-progress.enabled=true (see contracts/events/enrollment/InitializeProgress.v1.schema.json).
 */
@Component
@ConditionalOnProperty(name = "app.saga.initialize-progress.enabled", havingValue = "true")
public class ProgressCommandsListener {

    private final EventJson json;
    private final ProgressInitialization handler;

    public ProgressCommandsListener(EventJson json, ProgressInitialization handler) {
        this.json = json;
        this.handler = handler;
    }

    @KafkaListener(id = "content-progress-commands", topics = Topics.PROGRESS_COMMANDS)
    public void onMessage(String message) {
        handler.handle(json.read(message));
    }
}
