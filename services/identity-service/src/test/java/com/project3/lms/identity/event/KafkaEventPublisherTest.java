package com.project3.lms.identity.event;

import com.project3.lms.identity.domain.Role;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class KafkaEventPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
    private final KafkaEventPublisher publisher = new KafkaEventPublisher(kafka);
    private final UUID userId = UUID.randomUUID();

    @Test
    void userRegisteredCarriesTheProfile() {
        publisher.publishUserCreated(UserCreatedEvent.builder().userId(userId).email("a@b.c").fullName("Ann")
                .roles(Set.of(Role.RoleName.LEARNER)).occurredAt(Instant.parse("2026-12-20T10:00:00Z")).build());

        Map<String, Object> envelope = sent();
        assertThat(envelope).containsEntry("eventType", "UserRegistered").containsEntry("schemaVersion", 1)
                .containsEntry("occurredAt", "2026-12-20T10:00:00Z");
        assertThat(payload(envelope)).containsEntry("userId", userId.toString()).containsEntry("fullName", "Ann")
                .containsEntry("roles", List.of("LEARNER"));
    }

    @Test
    void statusChangesSayActiveOrInactive() {
        publisher.publishUserStatusChanged(UserStatusChangedEvent.builder().userId(userId).isActive(false)
                .occurredAt(Instant.now()).build());
        assertThat(payload(sent())).containsEntry("status", "INACTIVE");

        publisher.publishUserStatusChanged(UserStatusChangedEvent.builder().userId(userId).isActive(true)
                .occurredAt(Instant.now()).build());
        assertThat(payload(sent())).containsEntry("status", "ACTIVE");
    }

    @Test
    void roleChangesListEveryRole() {
        publisher.publishUserRolesChanged(userId, List.of(Role.RoleName.LEARNER, Role.RoleName.TRAINER));

        Map<String, Object> envelope = sent();
        assertThat(envelope).containsEntry("eventType", "UserRolesChanged");
        assertThat(payload(envelope)).containsEntry("roles", List.of("LEARNER", "TRAINER"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sent() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(kafka, org.mockito.Mockito.atLeastOnce()).send(eq("identity.user.events"), eq(userId.toString()), captor.capture());
        return (Map<String, Object>) captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> payload(Map<String, Object> envelope) {
        return (Map<String, Object>) envelope.get("payload");
    }
}
