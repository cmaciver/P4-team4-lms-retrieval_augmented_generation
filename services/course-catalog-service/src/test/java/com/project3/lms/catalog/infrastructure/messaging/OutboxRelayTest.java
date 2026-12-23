package com.project3.lms.catalog.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.common.Trace;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** Scheduled relay is effectively off here. */
@TestPropertySource(properties = "app.outbox.poll-interval=1h")
class OutboxRelayTest extends ServiceTest {

    @Autowired
    JdbcClient db;

    @Autowired
    Outbox outbox;

    @Autowired
    TransactionTemplate transaction;

    @SuppressWarnings("unchecked")
    KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

    @Test
    void anEventStaysQueuedWhileKafkaIsDown() {
        UUID id = UUID.randomUUID();
        when(kafka.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.failedFuture(new RuntimeException("down")));

        long left = alone(() -> {
            outbox.append(id, "topic", id.toString(), "Something", "payload");
            assertThatThrownBy(this::send).hasMessageContaining("down");
            return waiting(id);
        });

        assertThat(left).isEqualTo(1);
    }

    @Test
    void anEventIsSentOnlyOnce() {
        UUID id = UUID.randomUUID();
        when(kafka.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));

        long left = alone(() -> {
            outbox.append(id, "topic", id.toString(), "Something", "payload");
            send();
            return waiting(id);
        });

        assertThat(left).isZero();
    }

    @Test
    void anEventWrittenOutsideARequestStillCarriesItsTraceId() {
        UUID id = UUID.randomUUID();

        String traceparent = sentTraceparent(id, () -> {
            try (Trace.Scope trace = Trace.start("4bf92f3577b34da6a3ce929d0e0e4736")) {
                outbox.append(id, "topic", id.toString(), "Something", "payload");
            }
        });

        assertThat(traceparent).matches("00-4bf92f3577b34da6a3ce929d0e0e4736-[0-9a-f]{16}-01");
    }

    @Test
    void anEventWithNoTraceIsSentWithoutAHeader() {
        UUID id = UUID.randomUUID();

        String traceparent = sentTraceparent(id, () -> outbox.append(id, "topic", id.toString(), "Something", "payload"));

        assertThat(traceparent).isNull();
    }

    @Test
    void aSecondReplicaWaitsItsTurnSoEventsStayInOrder() {
        UUID id = UUID.randomUUID();
        transaction.executeWithoutResult(tx -> outbox.append(id, "topic", id.toString(), "Something", "payload"));

        long left = alone(() -> {
            Thread secondReplica = Thread.ofVirtual().start(this::relayWithoutWaiting);
            try {
                secondReplica.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return waiting(id);
        });

        verifyNoInteractions(kafka);
        assertThat(left).isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    private String sentTraceparent(UUID id, Runnable write) {
        ArgumentCaptor<ProducerRecord<String, String>> sent = ArgumentCaptor.forClass(ProducerRecord.class);
        when(kafka.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));
        alone(() -> {
            write.run();
            send();
            return null;
        });
        verify(kafka, atLeastOnce()).send(sent.capture());
        Header header = sent.getAllValues().stream()
                .filter(message -> id.toString().equals(message.key()))
                .findFirst().orElseThrow()
                .headers().lastHeader("traceparent");
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    // lock out other relays meanwhile
    private <T> T alone(Supplier<T> work) {
        return transaction.execute(tx -> {
            db.sql("select id from outbox_lock where id = 1 for update").query().listOfRows();
            T result = work.get();
            tx.setRollbackOnly();
            return result;
        });
    }

    private void send() {
        new OutboxRelay(db, kafka).sendWaitingEvents();
    }

    private void relayWithoutWaiting() {
        transaction.executeWithoutResult(tx -> new OutboxRelay(db, kafka).sendWaitingEvents());
    }

    private long waiting(UUID id) {
        return db.sql("select count(*) from outbox_event where id = ? and sent_at is null")
                .param(id.toString()).query(Long.class).single();
    }
}
