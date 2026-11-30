package com.cazka.auth.authentication.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.ToString;

@Getter
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class RefreshTokenRecord {

    @NonNull @ToString.Include private final UUID id;
    @NonNull @ToString.Include private final UUID userId;
    @NonNull private final UUID tokenFamilyId;
    @NonNull private final String tokenHash;
    @NonNull private final Instant expiresAt;
    private final Instant revokedAt;
    private final UUID replacedByTokenId;
    @NonNull private final Instant createdAt;

    @ToString.Include(name = "revoked")
    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isReplaced() {
        return replacedByTokenId != null;
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }

    public boolean isReused() {
        return isRevoked() || isReplaced();
    }
}
