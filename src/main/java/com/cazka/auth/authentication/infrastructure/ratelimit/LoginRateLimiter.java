package com.cazka.auth.authentication.infrastructure.ratelimit;

import com.cazka.auth.authentication.domain.exception.RateLimitExceededException;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class LoginRateLimiter {

    private final AuthProperties authProperties;
    private final AuthServiceMetrics metrics;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByKey =
            new ConcurrentHashMap<>();

    public LoginRateLimiter(
            AuthProperties authProperties, AuthServiceMetrics metrics, Clock clock) {
        this.authProperties = authProperties;
        this.metrics = metrics;
        this.clock = clock;
    }

    public void checkAndRecordAttempt(String clientIp) {
        AuthProperties.RateLimit config = authProperties.getAuth().getRateLimit();
        if (!config.isEnabled()) {
            return;
        }

        String key = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        Instant now = clock.instant();
        long windowSeconds = config.getWindowSeconds();
        int maxAttempts = config.getMaxAttempts();
        Instant cutoff = now.minusSeconds(windowSeconds);

        Deque<Instant> timestamps =
                attemptsByKey.computeIfAbsent(key, ignored -> new ArrayDeque<>());

        synchronized (timestamps) {
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxAttempts) {
                Instant oldest = timestamps.peekFirst();
                long retryAfter =
                        oldest != null
                                ? Math.max(
                                        1L,
                                        oldest.plusSeconds(windowSeconds).getEpochSecond()
                                                - now.getEpochSecond())
                                : windowSeconds;
                metrics.recordRateLimitRejected();
                throw new RateLimitExceededException(retryAfter);
            }
            timestamps.addLast(now);
        }
    }

    public void reset() {
        attemptsByKey.clear();
    }
}
