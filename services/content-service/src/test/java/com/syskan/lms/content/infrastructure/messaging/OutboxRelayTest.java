package com.syskan.lms.content.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.syskan.lms.content.config.MessagingProperties;
import com.syskan.lms.content.infrastructure.messaging.OutboxRepository.PendingMessage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

/** Relay behaviour when Kafka misbehaves (the happy path is in KafkaEndToEndTests). */
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    private final OutboxRepository outbox = mock(OutboxRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaOperations<String, String> kafka = mock(KafkaOperations.class);
    private final TransactionOperations tx = mock(TransactionOperations.class);
    private final MessagingProperties props = new MessagingProperties(true, 1, (short) 1, 3, 1000, 50, 1000, 500);
    private OutboxRelay relay;

    private final PendingMessage first = message();
    private final PendingMessage second = message();

    @BeforeEach
    void setUp() {
        when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        relay = new OutboxRelay(outbox, kafka, tx, Clock.fixed(NOW, ZoneOffset.UTC), props);
        when(outbox.lockOldestUnpublished(50)).thenReturn(List.of(first, second));
    }

    @AfterEach
    void clearInterrupt() {
        Thread.interrupted();
    }

    @Test
    void sendsAllAndMarksEachPublished() {
        when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));

        relay.run();

        verify(outbox).markPublished(first.id(), NOW);
        verify(outbox).markPublished(second.id(), NOW);
    }

    @Test
    void stopsAtFirstFailureToKeepOrder() {
        when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.failedFuture(new RuntimeException("down")));

        assertThat(relay.publishPending()).isZero();

        verify(outbox, never()).markPublished(any(), any());
        verify(kafka).send(first.topic(), first.key(), first.value());
        verify(kafka, never()).send(second.topic(), second.key(), second.value());
    }

    @Test
    void timeoutCountsAsFailure() throws Exception {
        CompletableFuture<SendResult<String, String>> future = futureThrowing(new TimeoutException());
        when(kafka.send(any(), any(), any())).thenReturn(future);

        assertThat(relay.publishPending()).isZero();
    }

    @Test
    void interruptionStopsAndKeepsTheInterruptFlag() throws Exception {
        CompletableFuture<SendResult<String, String>> future = futureThrowing(new InterruptedException());
        when(kafka.send(any(), any(), any())).thenReturn(future);

        assertThat(relay.publishPending()).isZero();
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void nothingToSend() {
        when(outbox.lockOldestUnpublished(50)).thenReturn(List.of());

        assertThat(relay.publishPending()).isZero();
    }

    @Test
    void transactionWithNoResultCountsAsZero() {
        doReturn(null).when(tx).execute(any());

        assertThat(relay.publishPending()).isZero();
    }

    @SuppressWarnings("unchecked")
    private static CompletableFuture<SendResult<String, String>> futureThrowing(Exception e) throws Exception {
        CompletableFuture<SendResult<String, String>> future = mock(CompletableFuture.class);
        when(future.get(anyLong(), eq(TimeUnit.MILLISECONDS))).thenThrow(e);
        return future;
    }

    private static PendingMessage message() {
        String key = UUID.randomUUID().toString();
        return new PendingMessage(UUID.randomUUID(), "progress.events", key, "{\"k\":\"" + key + "\"}");
    }

}
