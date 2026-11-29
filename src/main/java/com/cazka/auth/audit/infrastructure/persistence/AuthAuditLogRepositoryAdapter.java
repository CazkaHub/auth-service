package com.cazka.auth.audit.infrastructure.persistence;

import com.cazka.auth.audit.domain.AuthAuditLogRepository;
import com.cazka.auth.audit.domain.AuthenticationAuditEvent;
import org.springframework.stereotype.Repository;

@Repository
public class AuthAuditLogRepositoryAdapter implements AuthAuditLogRepository {

    private final SpringDataAuthAuditLogRepository springDataRepository;

    public AuthAuditLogRepositoryAdapter(SpringDataAuthAuditLogRepository springDataRepository) {
        this.springDataRepository = springDataRepository;
    }

    @Override
    public void save(AuthenticationAuditEvent event) {
        AuthAuditLogJpaEntity entity =
                new AuthAuditLogJpaEntity(
                        event.getId(),
                        event.getUserId(),
                        event.getAction(),
                        event.getTargetId(),
                        event.getIpAddress(),
                        event.getCreatedAt());
        springDataRepository.save(entity);
    }
}
