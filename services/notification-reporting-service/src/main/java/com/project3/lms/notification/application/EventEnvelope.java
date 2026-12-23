package com.project3.lms.notification.application;

import com.project3.lms.notification.common.InvalidEventException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The common wrapper every LMS Kafka event carries: eventId, eventType, payload (HLD 4.7).
 * Other envelope fields (occurredAt, schemaVersion, traceId) are not needed here and are ignored.
 */
public record EventEnvelope(String eventId, String eventType, Map<String, Object> payload) {

    public static EventEnvelope fromMap(Map<?, ?> raw) {
        String id = asText(raw.get("eventId"));
        String type = asText(raw.get("eventType"));
        if (id == null || type == null) {
            throw new InvalidEventException("Event envelope needs an eventId and an eventType.");
        }
        Map<String, Object> payload = new HashMap<>();
        if (raw.get("payload") instanceof Map<?, ?> p) {
            p.forEach((k, v) -> payload.put(String.valueOf(k), v));
        }
        return new EventEnvelope(id, type, payload);
    }

    /** Payload value as trimmed text, or null when absent/blank. */
    public String text(String key) {
        return asText(payload.get(key));
    }

    /** Payload value that must be there. */
    public String require(String key) {
        String value = text(key);
        if (value == null) {
            throw new InvalidEventException(eventType + " is missing '" + key + "'.");
        }
        return value;
    }

    public Integer integer(String key) {
        Object value = payload.get(key);
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value instanceof String s) {
            try {
                return Integer.valueOf(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    public Boolean bool(String key) {
        Object value = payload.get(key);
        if (value instanceof Boolean b) {
            return b;
        }
        String text = asText(value);
        return text == null ? null : Boolean.valueOf(text);
    }

    public List<String> textList(String key) {
        List<String> result = new ArrayList<>();
        if (payload.get(key) instanceof List<?> items) {
            for (Object item : items) {
                String text = asText(item);
                if (text != null) {
                    result.add(text);
                }
            }
        }
        return result;
    }

    private static String asText(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }
}
