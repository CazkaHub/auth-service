package com.cazka.auth.shared.observability;

import com.cazka.auth.shared.config.AuthProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Propagates {@code X-Request-Id}, logs every incoming Auth Service HTTP request with structured
 * MDC correlation fields, and records request-level Micrometer metrics via {@link
 * AuthServiceMetrics}.
 *
 * <p>Actuator endpoints ({@code /actuator/**}) and {@code /error} are excluded so container health
 * probes do not pollute authentication access logs or request metrics. Request and response
 * payloads, passwords, tokens, and {@code Authorization} headers are never logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthRequestLoggingFilter.class);

    public static final String HEADER_REQUEST_ID = "X-Request-Id";
    private static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";

    private final AuthServiceMetrics metrics;
    private final AuthProperties authProperties;

    public AuthRequestLoggingFilter(AuthServiceMetrics metrics, AuthProperties authProperties) {
        this.metrics = metrics;
        this.authProperties = authProperties;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        return path != null && (path.startsWith("/actuator") || path.equals("/error"));
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        long startNanos = System.nanoTime();
        String requestId = resolveRequestId(request);
        String clientIp = resolveClientIp(request);
        String method = request.getMethod();
        String path = request.getRequestURI();
        String operation = extractOperation(path);

        MDC.put("requestId", requestId);
        MDC.put("operation", operation);
        MDC.put("clientIp", clientIp);
        MDC.put("httpMethod", method);
        MDC.put("httpPath", path);
        response.setHeader(HEADER_REQUEST_ID, requestId);

        Throwable failure = null;
        try {
            filterChain.doFilter(request, response);
        } catch (Throwable ex) {
            failure = ex;
            throw ex;
        } finally {
            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            int status =
                    failure != null
                            ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR
                            : response.getStatus();
            String outcome = classifyOutcome(status, failure);

            MDC.put("operation", operation);
            MDC.put("httpStatus", String.valueOf(status));
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", outcome);

            metrics.recordHttpRequest(operation, method, status, outcome, duration);
            logAccess(method, path, operation, clientIp, status, outcome, duration, failure);

            MDC.remove("requestId");
            MDC.remove("operation");
            MDC.remove("clientIp");
            MDC.remove("httpMethod");
            MDC.remove("httpPath");
            MDC.remove("httpStatus");
            MDC.remove("durationMs");
            MDC.remove("outcome");
        }
    }

    private static void logAccess(
            String method,
            String path,
            String operation,
            String clientIp,
            int status,
            String outcome,
            Duration duration,
            Throwable failure) {
        if (failure != null || status >= 500) {
            LOGGER.error(
                    "Auth request completed method={} path={} operation={} clientIp={} status={} outcome={} durationMs={}",
                    method,
                    path,
                    operation,
                    clientIp,
                    status,
                    outcome,
                    duration.toMillis(),
                    failure);
        } else if (status >= 400) {
            LOGGER.warn(
                    "Auth request completed method={} path={} operation={} clientIp={} status={} outcome={} durationMs={}",
                    method,
                    path,
                    operation,
                    clientIp,
                    status,
                    outcome,
                    duration.toMillis());
        } else {
            LOGGER.info(
                    "Auth request completed method={} path={} operation={} clientIp={} status={} outcome={} durationMs={}",
                    method,
                    path,
                    operation,
                    clientIp,
                    status,
                    outcome,
                    duration.toMillis());
        }
    }

    private static String resolveRequestId(HttpServletRequest request) {
        String header = request.getHeader(HEADER_REQUEST_ID);
        return StringUtils.hasText(header) ? header.strip() : UUID.randomUUID().toString();
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (authProperties.getAuth().isTrustForwardedHeaders()) {
            String forwarded = request.getHeader(HEADER_FORWARDED_FOR);
            if (StringUtils.hasText(forwarded)) {
                int comma = forwarded.indexOf(',');
                return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).strip();
            }
        }
        return request.getRemoteAddr();
    }

    /**
     * Maps Auth Service request paths to bounded, low-cardinality operation identifiers suitable
     * for structured logs and Micrometer metric tags.
     */
    static String extractOperation(String path) {
        if (!StringUtils.hasText(path)) {
            return "auth.other";
        }
        return switch (path) {
            case "/api/v1/auth/login" -> "auth.login";
            case "/api/v1/auth/refresh" -> "auth.refresh";
            case "/api/v1/auth/logout" -> "auth.logout";
            case "/api/v1/auth/me" -> "auth.me";
            default -> "auth.other";
        };
    }

    private static String classifyOutcome(int status, Throwable failure) {
        if (failure != null || status >= 500) {
            return "server_error";
        }
        if (status >= 400) {
            return "client_error";
        }
        return "success";
    }
}
