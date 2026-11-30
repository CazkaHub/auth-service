package com.cazka.auth.audit.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataAuthAuditLogRepository
        extends JpaRepository<AuthAuditLogJpaEntity, UUID> {

    @Modifying
    @Query("DELETE FROM AuthAuditLogJpaEntity a WHERE a.userId = :userId")
    void deleteAllByUserId(@Param("userId") UUID userId);
}
