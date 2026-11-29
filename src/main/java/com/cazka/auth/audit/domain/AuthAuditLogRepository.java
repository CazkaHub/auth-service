package com.cazka.auth.audit.domain;

public interface AuthAuditLogRepository {

    void save(AuthenticationAuditEvent event);
}
