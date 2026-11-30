package com.cazka.auth.authentication.application;

import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.authentication.application.port.RefreshTokenGenerator;
import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import com.cazka.auth.authentication.domain.exception.AuthException;
import com.cazka.auth.authentication.domain.exception.RefreshTokenExpiredException;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RefreshAccessTokenUseCase {

    private static final String OPERATION = "TOKEN_REFRESH";

    @Autowired private RefreshTokenGenerator refreshTokenGenerator;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private RefreshTokenFamilyRevoker familyRevoker;
    @Autowired private UserRepository userRepository;
    @Autowired private AccessTokenProvider accessTokenProvider;
    @Autowired private AuthProperties authProperties;
    @Autowired private AuthServiceMetrics metrics;
    @Autowired private Clock clock;

    @Transactional(noRollbackFor = AuthException.class)
    public RefreshResult execute(String rawRefreshToken) {
        long startNanos = System.nanoTime();
        MDC.put("operation", OPERATION);
        try {
            Instant now = clock.instant();
            String tokenHash = refreshTokenGenerator.hashToken(rawRefreshToken);

            RefreshTokenRecord existingToken =
                    refreshTokenRepository
                            .findByTokenHashForUpdate(tokenHash)
                            .orElseThrow(RefreshTokenExpiredException::new);

            if (existingToken.isReused()) {
                familyRevoker.revokeFamily(existingToken.getTokenFamilyId(), now);
                metrics.recordRefreshTokenReuseDetected();
                logRejection(startNanos, "Refresh token reuse detected; token family revoked");
                throw new RefreshTokenExpiredException();
            }

            if (existingToken.isExpired(now)) {
                refreshTokenRepository.markRevoked(existingToken.getId(), now);
                logRejection(startNanos, "Refresh token expired");
                throw new RefreshTokenExpiredException();
            }

            UserAccount user = userRepository.findById(existingToken.getUserId()).orElse(null);
            if (user == null || !user.isActive()) {
                familyRevoker.revokeFamily(existingToken.getTokenFamilyId(), now);
                logRejection(startNanos, "Refresh token owner unavailable or inactive");
                throw new RefreshTokenExpiredException();
            }

            String nextRawRefreshToken = refreshTokenGenerator.generateRawToken();
            String nextTokenHash = refreshTokenGenerator.hashToken(nextRawRefreshToken);
            long refreshTtlSeconds =
                    authProperties.getSecurity().getJwt().getRefreshTokenTtlSeconds();

            UUID nextTokenId = UUID.randomUUID();
            RefreshTokenRecord rotatedToken =
                    new RefreshTokenRecord(
                            nextTokenId,
                            user.getId(),
                            existingToken.getTokenFamilyId(),
                            nextTokenHash,
                            now.plusSeconds(refreshTtlSeconds),
                            null,
                            null,
                            now);
            refreshTokenRepository.save(rotatedToken);
            refreshTokenRepository.markRotated(existingToken.getId(), now, nextTokenId);

            AuthenticatedUser authenticatedUser =
                    new AuthenticatedUser(user.getId(), user.getUsername(), user.getRole());
            String newAccessToken = accessTokenProvider.generateAccessToken(authenticatedUser, now);

            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", "SUCCESS");
            MDC.put("userId", user.getId().toString());
            metrics.recordOperation(OPERATION, "success", null, duration);
            log.info("Access token refreshed");

            return new RefreshResult(
                    newAccessToken,
                    nextRawRefreshToken,
                    accessTokenProvider.getAccessTokenTtlSeconds());
        } catch (RefreshTokenExpiredException ex) {
            if (MDC.get("outcome") == null) {
                logRejection(startNanos, "Refresh token not found or invalid");
            }
            throw ex;
        } catch (RuntimeException ex) {
            metrics.recordOperation(
                    OPERATION,
                    "failure",
                    "ERR_INTERNAL_SERVER_ERROR",
                    Duration.ofNanos(System.nanoTime() - startNanos));
            throw ex;
        } finally {
            MDC.remove("operation");
            MDC.remove("durationMs");
            MDC.remove("outcome");
            MDC.remove("errorCode");
            MDC.remove("userId");
        }
    }

    private void logRejection(long startNanos, String message) {
        Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
        MDC.put("durationMs", String.valueOf(duration.toMillis()));
        MDC.put("outcome", "REJECTED");
        MDC.put("errorCode", "ERR_REFRESH_TOKEN_EXPIRED");
        metrics.recordOperation(OPERATION, "rejected", "ERR_REFRESH_TOKEN_EXPIRED", duration);
        log.warn(message);
    }
}
