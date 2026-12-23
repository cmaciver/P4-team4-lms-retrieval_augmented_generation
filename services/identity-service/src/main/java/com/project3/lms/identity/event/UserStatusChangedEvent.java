package com.project3.lms.identity.event;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder
public class UserStatusChangedEvent {
    private UUID userId;
    private boolean isActive;
    private Instant occurredAt;
}