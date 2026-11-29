package com.cazka.auth.audit.infrastructure.persistence;

import com.cazka.auth.audit.domain.AuthAuditAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auth_audit_logs")
public class AuthAuditLogJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, updatable = false, length = 50)
    private AuthAuditAction action;

    @Column(name = "target_id", updatable = false)
    private UUID targetId;

    @Column(name = "ip_address", updatable = false, length = 45)
    private String ipAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuthAuditLogJpaEntity() {}

    public AuthAuditLogJpaEntity(
            UUID id,
            UUID userId,
            AuthAuditAction action,
            UUID targetId,
            String ipAddress,
            Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.action = action;
        this.targetId = targetId;
        this.ipAddress = ipAddress;
        this.createdAt = createdAt;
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
