package com.project3.lms.catalog.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

final class KafkaProbe implements AutoCloseable {

    record Received(String key, JsonNode event, String traceparent) {
        String type() {
            return event.path("eventType").asText();
        }

        JsonNode payload() {
            return event.path("payload");
        }
    }

    private static final ObjectMapper JSON = com.fasterxml.jackson.databind.json.JsonMapper.builder().build();

    private final KafkaConsumer<String, String> consumer;
    private final List<ConsumerRecord<String, String>> seen = new ArrayList<>();

    KafkaProbe(String bootstrapServers, String topic) {
        consumer = new KafkaConsumer<>(Map.of(
                "bootstrap.servers", bootstrapServers,
                "group.id", "probe-" + UUID.randomUUID(),
                "auto.offset.reset", "earliest"), new StringDeserializer(), new StringDeserializer());
        consumer.subscribe(List.of(topic));
    }

    static String event(String eventId, String type, String payload) {
        return event(eventId, type, Instant.now(), payload);
    }

    static String event(String eventId, String type, Instant occurredAt, String payload) {
        return """
                {"eventId": "%s", "eventType": "%s", "schemaVersion": 1, "occurredAt": "%s",
                 "traceId": "4bf92f3577b34da6a3ce929d0e0e4736", "payload": %s}""".formatted(eventId, type, occurredAt, payload);
    }

    List<Received> await(int count, Predicate<Received> wanted) {
        Instant deadline = Instant.now().plusSeconds(20);
        while (matching(wanted).size() < count && Instant.now().isBefore(deadline)) {
            poll(Duration.ofMillis(200));
        }
        List<Received> found = matching(wanted);
        assertThat(found).hasSizeGreaterThanOrEqualTo(count);
        return found;
    }

    String awaitRaw(String value) {
        Instant deadline = Instant.now().plusSeconds(20);
        while (seen.stream().noneMatch(r -> r.value().equals(value)) && Instant.now().isBefore(deadline)) {
            poll(Duration.ofMillis(200));
        }
        return seen.stream().map(ConsumerRecord::value).filter(value::equals).findFirst().orElse(null);
    }

    private void poll(Duration wait) {
        consumer.poll(wait).forEach(seen::add);
    }

    private List<Received> matching(Predicate<Received> wanted) {
        return seen.stream().map(KafkaProbe::received).filter(wanted).toList();
    }

    private static Received received(ConsumerRecord<String, String> r) {
        try {
            return parse(r);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Received parse(ConsumerRecord<String, String> r) throws com.fasterxml.jackson.core.JsonProcessingException {
        Header header = r.headers().lastHeader("traceparent");
        return new Received(r.key(), JSON.readTree(r.value()),
                header == null ? null : new String(header.value(), StandardCharsets.UTF_8));
    }

    @Override
    public void close() {
        consumer.close();
    }
}
