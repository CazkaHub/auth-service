package com.cazka.auth.authentication.infrastructure.persistence.refresh_token;

import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class RefreshTokenRepositoryAdapter implements RefreshTokenRepository {

    private final SpringDataRefreshTokenRepository springDataRepository;

    public RefreshTokenRepositoryAdapter(SpringDataRefreshTokenRepository springDataRepository) {
        this.springDataRepository = springDataRepository;
    }

    @Override
    public RefreshTokenRecord save(RefreshTokenRecord record) {
        RefreshTokenJpaEntity entity =
                new RefreshTokenJpaEntity(
                        record.getId(),
                        record.getUserId(),
                        record.getTokenFamilyId(),
                        record.getTokenHash(),
                        record.getExpiresAt(),
                        record.getRevokedAt(),
                        record.getReplacedByTokenId(),
                        record.getCreatedAt());
        RefreshTokenJpaEntity saved = springDataRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<RefreshTokenRecord> findByTokenHashForUpdate(String tokenHash) {
        return springDataRepository.findByTokenHashForUpdate(tokenHash).map(this::toDomain);
    }

    @Override
    public void markRotated(UUID tokenId, Instant revokedAt, UUID replacedByTokenId) {
        springDataRepository.markRotated(tokenId, revokedAt, replacedByTokenId);
    }

    @Override
    public void markRevoked(UUID tokenId, Instant revokedAt) {
        springDataRepository.markRevoked(tokenId, revokedAt);
    }

    @Override
    public void revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
        springDataRepository.revokeFamily(tokenFamilyId, revokedAt);
    }

    private RefreshTokenRecord toDomain(RefreshTokenJpaEntity entity) {
        return new RefreshTokenRecord(
                entity.getId(),
                entity.getUserId(),
                entity.getTokenFamilyId(),
                entity.getTokenHash(),
                entity.getExpiresAt(),
                entity.getRevokedAt(),
                entity.getReplacedByTokenId(),
                entity.getCreatedAt());
    }
}
