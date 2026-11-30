package com.cazka.auth.authentication.infrastructure.persistence.refresh_token;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataRefreshTokenRepository
        extends JpaRepository<RefreshTokenJpaEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM RefreshTokenJpaEntity t WHERE t.tokenHash = :tokenHash")
    Optional<RefreshTokenJpaEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query(
            "UPDATE RefreshTokenJpaEntity t SET t.revokedAt = :revokedAt, t.replacedByTokenId = :replacedByTokenId "
                    + "WHERE t.id = :tokenId AND t.revokedAt IS NULL")
    void markRotated(
            @Param("tokenId") UUID tokenId,
            @Param("revokedAt") Instant revokedAt,
            @Param("replacedByTokenId") UUID replacedByTokenId);

    @Modifying
    @Query(
            "UPDATE RefreshTokenJpaEntity t SET t.revokedAt = :revokedAt "
                    + "WHERE t.id = :tokenId AND t.revokedAt IS NULL")
    void markRevoked(@Param("tokenId") UUID tokenId, @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query(
            "UPDATE RefreshTokenJpaEntity t SET t.revokedAt = :revokedAt "
                    + "WHERE t.tokenFamilyId = :tokenFamilyId AND t.revokedAt IS NULL")
    void revokeFamily(
            @Param("tokenFamilyId") UUID tokenFamilyId, @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query(
            "UPDATE RefreshTokenJpaEntity t SET t.revokedAt = :revokedAt "
                    + "WHERE t.userId = :userId AND t.revokedAt IS NULL")
    void revokeAllByUserId(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query("UPDATE RefreshTokenJpaEntity t SET t.replacedByTokenId = NULL WHERE t.userId = :userId")
    void clearReplacementLinksByUserId(@Param("userId") UUID userId);

    @Modifying
    @Query("DELETE FROM RefreshTokenJpaEntity t WHERE t.userId = :userId")
    void deleteAllByUserId(@Param("userId") UUID userId);
}
