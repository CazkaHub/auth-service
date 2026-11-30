package com.cazka.auth.shared.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Custom Micrometer meters tracking Auth Service HTTP traffic, core authentication use cases, and
 * security signals.
 *
 * <ul>
 *   <li>{@value #REQUEST_TIMER} - count and latency of incoming HTTP requests to Auth Service,
 *       tagged with {@code operation}, {@code method}, {@code status}, and {@code outcome}.
 *   <li>{@value #OPERATION_TIMER} - count and latency of core authentication use cases ({@code
 *       USER_LOGIN}, {@code TOKEN_REFRESH}, {@code USER_LOGOUT}, {@code CURRENT_USER_LOOKUP}),
 *       tagged with {@code operation}, {@code outcome}, and {@code error_code}.
 *   <li>{@value #REFRESH_REUSE_COUNTER} - count of detected refresh token reuse attempts that
 *       triggered token-family revocation.
 *   <li>{@value #RATE_LIMIT_REJECTED_COUNTER} - count of login requests rejected by login rate
 *       limiting.
 *   <li>{@value #TOKEN_VALIDATION_REJECTED_COUNTER} - count of bearer access tokens rejected during
 *       request authentication, tagged with {@code error_code}.
 * </ul>
 */
@Component
public class AuthServiceMetrics {

    public static final String METRIC_PREFIX = "cazka.auth";
    public static final String REQUEST_TIMER = METRIC_PREFIX + ".requests";
    public static final String OPERATION_TIMER = METRIC_PREFIX + ".operations";
    public static final String REFRESH_REUSE_COUNTER = METRIC_PREFIX + ".refresh.reuse.detected";
    public static final String RATE_LIMIT_REJECTED_COUNTER = METRIC_PREFIX + ".rate_limit.rejected";
    public static final String TOKEN_VALIDATION_REJECTED_COUNTER =
            METRIC_PREFIX + ".token.validation.rejected";

    public static final String TAG_OPERATION = "operation";
    public static final String TAG_METHOD = "method";
    public static final String TAG_STATUS = "status";
    public static final String TAG_OUTCOME = "outcome";
    public static final String TAG_ERROR_CODE = "error_code";

    private static final String UNKNOWN = "unknown";
    private static final String NONE = "none";

    private final MeterRegistry registry;

    public AuthServiceMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordHttpRequest(
            String operation, String method, int status, String outcome, Duration duration) {
        Timer.builder(REQUEST_TIMER)
                .description("Incoming HTTP requests served by Auth Service")
                .tag(TAG_OPERATION, normalizeTag(operation, UNKNOWN))
                .tag(TAG_METHOD, normalizeTag(method, "UNKNOWN"))
                .tag(TAG_STATUS, String.valueOf(status))
                .tag(TAG_OUTCOME, normalizeTag(outcome, UNKNOWN))
                .register(registry)
                .record(duration);
    }

    public void recordOperation(
            String operation, String outcome, String errorCode, Duration duration) {
        Timer.builder(OPERATION_TIMER)
                .description("Execution latency and outcome of Auth Service use cases")
                .tag(TAG_OPERATION, normalizeTag(operation, UNKNOWN))
                .tag(TAG_OUTCOME, normalizeTag(outcome, UNKNOWN))
                .tag(TAG_ERROR_CODE, normalizeTag(errorCode, NONE))
                .register(registry)
                .record(duration);
    }

    public void recordRefreshTokenReuseDetected() {
        Counter.builder(REFRESH_REUSE_COUNTER)
                .description("Refresh token reuse detections that triggered family revocation")
                .register(registry)
                .increment();
    }

    public void recordRateLimitRejected() {
        Counter.builder(RATE_LIMIT_REJECTED_COUNTER)
                .description("Login requests rejected due to rate limit enforcement")
                .register(registry)
                .increment();
    }

    public void recordTokenValidationRejected(String errorCode) {
        Counter.builder(TOKEN_VALIDATION_REJECTED_COUNTER)
                .description("Bearer access tokens rejected during authentication")
                .tag(TAG_ERROR_CODE, normalizeTag(errorCode, UNKNOWN))
                .register(registry)
                .increment();
    }

    private static String normalizeTag(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }
}
