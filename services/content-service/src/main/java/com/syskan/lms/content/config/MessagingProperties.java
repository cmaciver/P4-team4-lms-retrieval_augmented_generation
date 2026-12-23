package com.syskan.lms.content.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Kafka settings under app.messaging (see application.yml).
 *
 * @param enabled                  master switch: listeners, topic creation and the outbox relay
 * @param partitions               partitions for topics this service creates
 * @param replicas                 replication factor for topics this service creates (1 in dev)
 * @param consumerRetries          retries after the first failed attempt, before the dead-letter topic
 * @param consumerRetryIntervalMs  pause between those retries
 * @param outboxBatchSize          rows the relay sends per run
 * @param outboxPollingIntervalMs  pause between relay runs
 * @param sendTimeoutMs            how long the relay waits for Kafka to confirm one message
 */
@ConfigurationProperties("app.messaging")
public record MessagingProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("3") int partitions,
        @DefaultValue("1") short replicas,
        @DefaultValue("3") int consumerRetries,
        @DefaultValue("1000") long consumerRetryIntervalMs,
        @DefaultValue("50") int outboxBatchSize,
        @DefaultValue("1000") long outboxPollingIntervalMs,
        @DefaultValue("10000") long sendTimeoutMs) {
}
