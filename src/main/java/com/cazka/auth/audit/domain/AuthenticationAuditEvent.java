package com.cazka.auth.audit.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;

@Getter
@AllArgsConstructor
public class AuthenticationAuditEvent {

    @NonNull private final UUID id;
    @NonNull private final UUID userId;
    @NonNull private final AuthAuditAction action;
    private final UUID targetId;
    private final String ipAddress;
    @NonNull private final Instant createdAt;
}
