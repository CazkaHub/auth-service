package com.cazka.auth.audit.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class AuthenticationAuditEvent {

    private final UUID id;
    private final UUID userId;
    private final AuthAuditAction action;
    private final UUID targetId;
    private final String ipAddress;
    private final Instant createdAt;

    public AuthenticationAuditEvent(
            UUID id,
            UUID userId,
            AuthAuditAction action,
            UUID targetId,
            String ipAddress,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.action = Objects.requireNonNull(action, "action must not be null");
        this.targetId = targetId;
        this.ipAddress = ipAddress;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public AuthAuditAction getAction() {
        return action;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
