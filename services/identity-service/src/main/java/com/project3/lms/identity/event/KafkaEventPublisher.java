package com.project3.lms.identity.event;

import com.project3.lms.identity.domain.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sends user events in the envelope every service shares (contracts/events/envelope.schema.json). */
@Component
@RequiredArgsConstructor
public class KafkaEventPublisher {

    private static final String TOPIC = "identity.user.events";
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishUserCreated(UserCreatedEvent event) {
        send("UserRegistered", event.getUserId(), event.getOccurredAt(), Map.of(
                "userId", event.getUserId().toString(),
                "email", event.getEmail(),
                "fullName", event.getFullName(),
                "status", "ACTIVE",
                "roles", names(event.getRoles())));
    }

    public void publishUserStatusChanged(UserStatusChangedEvent event) {
        send("UserStatusChanged", event.getUserId(), event.getOccurredAt(), Map.of(
                "userId", event.getUserId().toString(),
                "status", event.isActive() ? "ACTIVE" : "INACTIVE"));
    }

    /** roles is everything the user holds now, not just what was added. */
    public void publishUserRolesChanged(UUID userId, Collection<Role.RoleName> roles) {
        send("UserRolesChanged", userId, Instant.now(), Map.of(
                "userId", userId.toString(),
                "roles", names(roles)));
    }

    private void send(String eventType, UUID userId, Instant occurredAt, Map<String, Object> payload) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", UUID.randomUUID().toString());
        envelope.put("eventType", eventType);
        envelope.put("schemaVersion", 1);
        envelope.put("occurredAt", occurredAt.toString());
        envelope.put("traceId", null);
        envelope.put("payload", payload);
        kafkaTemplate.send(TOPIC, userId.toString(), envelope);
    }

    private static List<String> names(Collection<Role.RoleName> roles) {
        return roles.stream().map(Enum::name).toList();
    }
}
