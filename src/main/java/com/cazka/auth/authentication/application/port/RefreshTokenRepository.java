package com.cazka.auth.authentication.application.port;

import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {

    RefreshTokenRecord save(RefreshTokenRecord record);

    Optional<RefreshTokenRecord> findByTokenHashForUpdate(String tokenHash);

    void markRotated(UUID tokenId, Instant revokedAt, UUID replacedByTokenId);

    void markRevoked(UUID tokenId, Instant revokedAt);

    void revokeFamily(UUID tokenFamilyId, Instant revokedAt);
}
