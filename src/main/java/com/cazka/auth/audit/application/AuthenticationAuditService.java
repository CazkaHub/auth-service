package com.cazka.auth.audit.application;

import com.cazka.auth.audit.domain.AuthAuditAction;
import com.cazka.auth.audit.domain.AuthAuditLogRepository;
import com.cazka.auth.audit.domain.AuthenticationAuditEvent;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AuthenticationAuditService {

    private static final int MAX_IP_LENGTH = 45;

    private final AuthAuditLogRepository auditLogRepository;

    public AuthenticationAuditService(AuthAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void recordLogin(UUID userId, String ipAddress, Instant occurredAt) {
        record(userId, AuthAuditAction.LOGIN, null, ipAddress, occurredAt);
    }

    public void recordLogout(UUID userId, String ipAddress, Instant occurredAt) {
        record(userId, AuthAuditAction.LOGOUT, null, ipAddress, occurredAt);
    }

    private void record(
            UUID userId,
            AuthAuditAction action,
            UUID targetId,
            String ipAddress,
            Instant occurredAt) {
        String sanitizedIp = sanitizeIp(ipAddress);
        AuthenticationAuditEvent event =
                new AuthenticationAuditEvent(
                        UUID.randomUUID(), userId, action, targetId, sanitizedIp, occurredAt);
        auditLogRepository.save(event);
    }

    private String sanitizeIp(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            return null;
        }
        String trimmed = ipAddress.trim();
        return trimmed.length() > MAX_IP_LENGTH ? trimmed.substring(0, MAX_IP_LENGTH) : trimmed;
    }
}
