package com.cazka.auth.authentication.application;

import com.cazka.auth.audit.application.AuthenticationAuditService;
import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.authentication.application.port.PasswordHasher;
import com.cazka.auth.authentication.application.port.RefreshTokenGenerator;
import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import com.cazka.auth.authentication.domain.exception.AccountInactiveException;
import com.cazka.auth.authentication.domain.exception.InvalidCredentialsException;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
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
public class LoginUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(LoginUserUseCase.class);
    private static final String OPERATION = "USER_LOGIN";

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final AccessTokenProvider accessTokenProvider;
    private final RefreshTokenGenerator refreshTokenGenerator;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthenticationAuditService auditService;
    private final AuthProperties authProperties;
    private final AuthServiceMetrics metrics;
    private final Clock clock;

    public LoginUserUseCase(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            AccessTokenProvider accessTokenProvider,
            RefreshTokenGenerator refreshTokenGenerator,
            RefreshTokenRepository refreshTokenRepository,
            AuthenticationAuditService auditService,
            AuthProperties authProperties,
            AuthServiceMetrics metrics,
            Clock clock) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.accessTokenProvider = accessTokenProvider;
        this.refreshTokenGenerator = refreshTokenGenerator;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
        this.authProperties = authProperties;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Transactional
    public LoginResult execute(String username, String password, String ipAddress) {
        long startNanos = System.nanoTime();
        MDC.put("operation", OPERATION);
        try {
            UserAccount user =
                    userRepository
                            .findByUsername(username)
                            .orElseThrow(InvalidCredentialsException::new);

            if (!user.isActive()) {
                logRejection(startNanos, "ERR_ACCOUNT_INACTIVE", user.getId());
                throw new AccountInactiveException();
            }

            if (!passwordHasher.matches(password, user.getPasswordHash())) {
                logRejection(startNanos, "ERR_INVALID_CREDENTIALS", null);
                throw new InvalidCredentialsException();
            }

            Instant now = clock.instant();
            AuthenticatedUser authenticatedUser =
                    new AuthenticatedUser(user.getId(), user.getUsername(), user.getRole());

            String accessToken = accessTokenProvider.generateAccessToken(authenticatedUser, now);
            String rawRefreshToken = refreshTokenGenerator.generateRawToken();
            String refreshTokenHash = refreshTokenGenerator.hashToken(rawRefreshToken);

            long refreshTtlSeconds =
                    authProperties.getSecurity().getJwt().getRefreshTokenTtlSeconds();
            RefreshTokenRecord refreshTokenRecord =
                    new RefreshTokenRecord(
                            UUID.randomUUID(),
                            user.getId(),
                            UUID.randomUUID(),
                            refreshTokenHash,
                            now.plusSeconds(refreshTtlSeconds),
                            null,
                            null,
                            now);
            refreshTokenRepository.save(refreshTokenRecord);

            auditService.recordLogin(user.getId(), ipAddress, now);

            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", "SUCCESS");
            MDC.put("userId", user.getId().toString());
            metrics.recordOperation(OPERATION, "success", null, duration);
            log.info("Dashboard login completed");

            return new LoginResult(
                    accessToken,
                    rawRefreshToken,
                    accessTokenProvider.getAccessTokenTtlSeconds(),
                    user);
        } catch (InvalidCredentialsException ex) {
            if (MDC.get("outcome") == null) {
                logRejection(startNanos, ex.getErrorCode(), null);
            }
            throw ex;
        } catch (AccountInactiveException ex) {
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

    private void logRejection(long startNanos, String errorCode, UUID userId) {
        Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
        MDC.put("durationMs", String.valueOf(duration.toMillis()));
        MDC.put("outcome", "REJECTED");
        MDC.put("errorCode", errorCode);
        if (userId != null) {
            MDC.put("userId", userId.toString());
        }
        metrics.recordOperation(OPERATION, "rejected", errorCode, duration);
        log.warn("Dashboard login rejected");
    }
}
