package com.cazka.auth.authentication.application;

import com.cazka.auth.authentication.domain.exception.UserNotFoundException;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetCurrentUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetCurrentUserUseCase.class);
    private static final String OPERATION = "CURRENT_USER_LOOKUP";

    private final UserRepository userRepository;
    private final AuthServiceMetrics metrics;

    public GetCurrentUserUseCase(UserRepository userRepository, AuthServiceMetrics metrics) {
        this.userRepository = userRepository;
        this.metrics = metrics;
    }

    @Transactional(readOnly = true)
    public UserAccount execute(UUID userId) {
        long startNanos = System.nanoTime();
        MDC.put("operation", OPERATION);
        try {
            UserAccount user =
                    userRepository.findById(userId).orElseThrow(UserNotFoundException::new);

            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", "SUCCESS");
            MDC.put("userId", user.getId().toString());
            metrics.recordOperation(OPERATION, "success", null, duration);
            log.debug("Current user profile resolved");

            return user;
        } catch (UserNotFoundException ex) {
            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", "REJECTED");
            MDC.put("errorCode", ex.getErrorCode());
            metrics.recordOperation(OPERATION, "rejected", ex.getErrorCode(), duration);
            log.warn("Current user profile not found");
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
