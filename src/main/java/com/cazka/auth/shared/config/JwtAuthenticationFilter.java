package com.cazka.auth.shared.config;

import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.exception.AuthException;
import com.cazka.auth.shared.api.ApiErrorResponse;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final AccessTokenProvider accessTokenProvider;
    private final ObjectMapper objectMapper;
    private final AuthServiceMetrics metrics;
    private final Clock clock;

    public JwtAuthenticationFilter(
            AccessTokenProvider accessTokenProvider,
            ObjectMapper objectMapper,
            AuthServiceMetrics metrics,
            Clock clock) {
        this.accessTokenProvider = accessTokenProvider;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        return "/api/v1/auth/login".equals(path) || "/api/v1/auth/refresh".equals(path);
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        try {
            AuthenticatedUser authenticatedUser = accessTokenProvider.parseAndValidate(token);
            SimpleGrantedAuthority authority =
                    new SimpleGrantedAuthority("ROLE_" + authenticatedUser.getRole().name());
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            authenticatedUser, null, List.of(authority));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);
        } catch (AuthException ex) {
            logTokenFailure(ex.getErrorCode());
            writeErrorResponse(response, ex);
        }
    }

    private void logTokenFailure(String errorCode) {
        metrics.recordTokenValidationRejected(errorCode);
        MDC.put("operation", "TOKEN_VALIDATE");
        MDC.put("outcome", "REJECTED");
        MDC.put("errorCode", errorCode);
        try {
            log.warn("Bearer access token rejected");
        } finally {
            MDC.remove("operation");
            MDC.remove("outcome");
            MDC.remove("errorCode");
        }
    }

    private void writeErrorResponse(HttpServletResponse response, AuthException ex)
            throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(ex.getHttpStatus());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiErrorResponse body =
                ApiErrorResponse.of(ex.getErrorCode(), ex.getMessage(), clock.instant());
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
