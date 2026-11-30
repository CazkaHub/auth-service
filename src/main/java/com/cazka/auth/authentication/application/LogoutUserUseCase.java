package com.cazka.auth.authentication.application;

import com.cazka.auth.audit.application.AuthenticationAuditService;
import com.cazka.auth.authentication.application.port.RefreshTokenGenerator;
import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogoutUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(LogoutUserUseCase.class);
    private static final String OPERATION = "USER_LOGOUT";

    private final RefreshTokenGenerator refreshTokenGenerator;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthenticationAuditService auditService;
    private final AuthServiceMetrics metrics;
    private final Clock clock;

    public LogoutUserUseCase(
            RefreshTokenGenerator refreshTokenGenerator,
            RefreshTokenRepository refreshTokenRepository,
            AuthenticationAuditService auditService,
            AuthServiceMetrics metrics,
            Clock clock) {
        this.refreshTokenGenerator = refreshTokenGenerator;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Transactional
    public Instant execute(UUID authenticatedUserId, String rawRefreshToken, String ipAddress) {
        long startNanos = System.nanoTime();
        MDC.put("operation", OPERATION);
        try {
            Instant now = clock.instant();
            String tokenHash = refreshTokenGenerator.hashToken(rawRefreshToken);

            RefreshTokenRecord tokenRecord =
                    refreshTokenRepository
                            .findByTokenHashForUpdate(tokenHash)
                            .orElseThrow(UnauthorizedException::new);

            if (!tokenRecord.getUserId().equals(authenticatedUserId)) {
                throw new UnauthorizedException();
            }

            refreshTokenRepository.revokeFamily(tokenRecord.getTokenFamilyId(), now);
            auditService.recordLogout(authenticatedUserId, ipAddress, now);

            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", "SUCCESS");
            MDC.put("userId", authenticatedUserId.toString());
            metrics.recordOperation(OPERATION, "success", null, duration);
            log.info("Dashboard logout completed");

            return now;
        } catch (UnauthorizedException ex) {
            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", "REJECTED");
            MDC.put("errorCode", ex.getErrorCode());
            metrics.recordOperation(OPERATION, "rejected", ex.getErrorCode(), duration);
            log.warn("Dashboard logout rejected");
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
}
