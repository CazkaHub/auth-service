package com.cazka.auth.authentication.application;

import com.cazka.auth.audit.application.AuthenticationAuditService;
import com.cazka.auth.authentication.application.port.RefreshTokenGenerator;
import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import java.time.Clock;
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
    private final Clock clock;

    public LogoutUserUseCase(
            RefreshTokenGenerator refreshTokenGenerator,
            RefreshTokenRepository refreshTokenRepository,
            AuthenticationAuditService auditService,
            Clock clock) {
        this.refreshTokenGenerator = refreshTokenGenerator;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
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

            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            MDC.put("durationMs", String.valueOf(durationMs));
            MDC.put("outcome", "SUCCESS");
            MDC.put("userId", authenticatedUserId.toString());
            log.info("Dashboard logout completed");

            return now;
        } catch (UnauthorizedException ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            MDC.put("durationMs", String.valueOf(durationMs));
            MDC.put("outcome", "REJECTED");
            MDC.put("errorCode", ex.getErrorCode());
            log.warn("Dashboard logout rejected");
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
