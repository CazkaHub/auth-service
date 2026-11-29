package com.cazka.auth.authentication.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class RefreshTokenRecord {

    private final UUID id;
    private final UUID userId;
    private final UUID tokenFamilyId;
    private final String tokenHash;
    private final Instant expiresAt;
    private final Instant revokedAt;
    private final UUID replacedByTokenId;
    private final Instant createdAt;

    public RefreshTokenRecord(
            UUID id,
            UUID userId,
            UUID tokenFamilyId,
            String tokenHash,
            Instant expiresAt,
            Instant revokedAt,
            UUID replacedByTokenId,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.tokenFamilyId =
                Objects.requireNonNull(tokenFamilyId, "tokenFamilyId must not be null");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash must not be null");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        this.revokedAt = revokedAt;
        this.replacedByTokenId = replacedByTokenId;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getTokenFamilyId() {
        return tokenFamilyId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public UUID getReplacedByTokenId() {
        return replacedByTokenId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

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

    @Override
    public String toString() {
        return "RefreshTokenRecord{id="
                + id
                + ", userId="
                + userId
                + ", revoked="
                + isRevoked()
                + "}";
    }
}
