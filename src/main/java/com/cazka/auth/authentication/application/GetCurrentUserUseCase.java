package com.cazka.auth.authentication.application;

import com.cazka.auth.authentication.domain.exception.UserNotFoundException;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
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

    public GetCurrentUserUseCase(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserAccount execute(UUID userId) {
        long startNanos = System.nanoTime();
        MDC.put("operation", OPERATION);
        try {
            UserAccount user =
                    userRepository.findById(userId).orElseThrow(UserNotFoundException::new);

            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            MDC.put("durationMs", String.valueOf(durationMs));
            MDC.put("outcome", "SUCCESS");
            MDC.put("userId", user.getId().toString());
            log.debug("Current user profile resolved");

            return user;
        } catch (UserNotFoundException ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            MDC.put("durationMs", String.valueOf(durationMs));
            MDC.put("outcome", "REJECTED");
            MDC.put("errorCode", ex.getErrorCode());
            log.warn("Current user profile not found");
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
