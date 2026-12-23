package com.project3.lms.notification.application;

import com.project3.lms.notification.common.InvalidEventException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventEnvelopeTest {

    private static EventEnvelope envelope(Map<String, Object> payload) {
        Map<String, Object> raw = new HashMap<>();
        raw.put("eventId", " e1 ");
        raw.put("eventType", "Thing");
        raw.put("payload", payload);
        return EventEnvelope.fromMap(raw);
    }

    @Test
    void readsEnvelopeAndTrimsText() {
        EventEnvelope e = envelope(Map.of("name", "  Ann  "));
        assertThat(e.eventId()).isEqualTo("e1");
        assertThat(e.eventType()).isEqualTo("Thing");
        assertThat(e.text("name")).isEqualTo("Ann");
        assertThat(e.text("missing")).isNull();
    }

    @Test
    void blankTextCountsAsMissing() {
        assertThat(envelope(Map.of("name", "   ")).text("name")).isNull();
    }

    @Test
    void requireThrowsWhenMissing() {
        EventEnvelope e = envelope(Map.of());
        assertThatThrownBy(() -> e.require("learnerId")).isInstanceOf(InvalidEventException.class).hasMessageContaining("learnerId");
    }

    @Test
    void integerAcceptsNumbersAndNumericText() {
        EventEnvelope e = envelope(Map.of("a", 5, "b", " 7 ", "c", "x", "d", true));
        assertThat(e.integer("a")).isEqualTo(5);
        assertThat(e.integer("b")).isEqualTo(7);
        assertThat(e.integer("c")).isNull();
        assertThat(e.integer("d")).isNull();
        assertThat(e.integer("missing")).isNull();
    }

    @Test
    void boolAcceptsBooleansAndText() {
        EventEnvelope e = envelope(Map.of("a", true, "b", "false", "c", " "));
        assertThat(e.bool("a")).isTrue();
        assertThat(e.bool("b")).isFalse();
        assertThat(e.bool("c")).isNull();
        assertThat(e.bool("missing")).isNull();
    }

    @Test
    void textListSkipsBlankItemsAndNonLists() {
        EventEnvelope e = envelope(Map.of("roles", List.of("ADMIN", " ", "LEARNER"), "notAList", "x"));
        assertThat(e.textList("roles")).containsExactly("ADMIN", "LEARNER");
        assertThat(e.textList("notAList")).isEmpty();
        assertThat(e.textList("missing")).isEmpty();
    }

    @Test
    void missingPayloadMeansEmptyPayload() {
        EventEnvelope e = EventEnvelope.fromMap(Map.of("eventId", "e1", "eventType", "Thing"));
        assertThat(e.payload()).isEmpty();
    }

    @Test
    void envelopeWithoutIdOrTypeIsInvalid() {
        assertThatThrownBy(() -> EventEnvelope.fromMap(Map.of("eventType", "Thing"))).isInstanceOf(InvalidEventException.class);
        assertThatThrownBy(() -> EventEnvelope.fromMap(Map.of("eventId", "e1"))).isInstanceOf(InvalidEventException.class);
    }
}
