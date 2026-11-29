package com.cazka.auth.audit.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataAuthAuditLogRepository
        extends JpaRepository<AuthAuditLogJpaEntity, UUID> {}
