package com.cazka.auth.authentication.application;

import com.cazka.auth.authentication.domain.exception.UserNotFoundException;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import java.time.Duration;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class GetCurrentUserUseCase {

    private static final String OPERATION = "CURRENT_USER_LOOKUP";

    @Autowired private UserRepository userRepository;
    @Autowired private AuthServiceMetrics metrics;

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
