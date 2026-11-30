package com.cazka.auth.shared.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cazka.auth.audit.infrastructure.persistence.SpringDataAuthAuditLogRepository;
import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.authentication.application.port.PasswordHasher;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.infrastructure.persistence.refresh_token.SpringDataRefreshTokenRepository;
import com.cazka.auth.authentication.infrastructure.ratelimit.LoginRateLimiter;
import com.cazka.auth.support.TestRsaKeySupport;
import com.cazka.auth.user.domain.UserRole;
import com.cazka.auth.user.infrastructure.persistence.SpringDataUserRepository;
import com.cazka.auth.user.infrastructure.persistence.UserJpaEntity;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AuthObservabilityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private PasswordHasher passwordHasher;
    @Autowired private AccessTokenProvider accessTokenProvider;
    @Autowired private LoginRateLimiter loginRateLimiter;
    @Autowired private SpringDataUserRepository userRepository;
    @Autowired private SpringDataRefreshTokenRepository refreshTokenRepository;
    @Autowired private SpringDataAuthAuditLogRepository auditLogRepository;

    private UUID ownerId;

    @DynamicPropertySource
    static void registerJwtKeys(DynamicPropertyRegistry registry) {
        registry.add("cazka.security.jwt.private-key", TestRsaKeySupport::sharedPrivateKeyPem);
        registry.add("cazka.security.jwt.public-key", TestRsaKeySupport::sharedPublicKeyPem);
    }

    @BeforeEach
    void setUp() {
        loginRateLimiter.reset();
        refreshTokenRepository.deleteAll();
        auditLogRepository.deleteAll();
        userRepository.deleteAll();

        Instant now = Instant.now();
        ownerId = UUID.randomUUID();
        userRepository.save(
                new UserJpaEntity(
                        ownerId,
                        "obs_owner",
                        passwordHasher.hash("SuperSecretPass!99"),
                        UserRole.OWNER,
                        true,
                        now,
                        now));
    }

    @Test
    void requestLoggingFilterRecordsHttpMetricsAndExcludesActuatorProbes() throws Exception {
        long loginCountBefore =
                timerCount(AuthServiceMetrics.REQUEST_TIMER, "auth.login", "200", "success");
        long otherCountBefore =
                timerCount(AuthServiceMetrics.REQUEST_TIMER, "auth.other", "200", "success");

        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("X-Request-Id", "req-obs-001")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"username\":\"obs_owner\",\"password\":\"SuperSecretPass!99\"}"))
                        .andExpect(status().isOk())
                        .andExpect(header().string("X-Request-Id", "req-obs-001"))
                        .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.path("data").path("accessToken").asString();

        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"));

        // Actuator health probes must be excluded from AuthRequestLoggingFilter metrics
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());

        assertThat(timerCount(AuthServiceMetrics.REQUEST_TIMER, "auth.login", "200", "success"))
                .isEqualTo(loginCountBefore + 1);
        assertThat(timerCount(AuthServiceMetrics.REQUEST_TIMER, "auth.me", "200", "success"))
                .isGreaterThanOrEqualTo(1L);
        assertThat(timerCount(AuthServiceMetrics.REQUEST_TIMER, "auth.other", "200", "success"))
                .isEqualTo(otherCountBefore);

        Timer loginUseCaseTimer =
                meterRegistry
                        .find(AuthServiceMetrics.OPERATION_TIMER)
                        .tag(AuthServiceMetrics.TAG_OPERATION, "USER_LOGIN")
                        .tag(AuthServiceMetrics.TAG_OUTCOME, "success")
                        .timer();
        assertThat(loginUseCaseTimer).isNotNull();
        assertThat(loginUseCaseTimer.count()).isGreaterThanOrEqualTo(1L);
    }

    @Test
    void securitySignalsRecordMetricsWithoutLeakingCredentialsToApplicationLogs() throws Exception {
        Logger appLogger = (Logger) LoggerFactory.getLogger("com.cazka.auth");
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
        listAppender.start();
        appLogger.addAppender(listAppender);

        double reuseBefore = counterCount(AuthServiceMetrics.REFRESH_REUSE_COUNTER);
        double rateLimitBefore = counterCount(AuthServiceMetrics.RATE_LIMIT_REJECTED_COUNTER);
        double expiredTokenBefore =
                counterCount(
                        AuthServiceMetrics.TOKEN_VALIDATION_REJECTED_COUNTER,
                        AuthServiceMetrics.TAG_ERROR_CODE,
                        "ERR_TOKEN_EXPIRED");

        try {
            // 1. Valid login
            MvcResult loginResult =
                    mockMvc.perform(
                                    post("/api/v1/auth/login")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(
                                                    "{\"username\":\"obs_owner\",\"password\":\"SuperSecretPass!99\"}"))
                            .andExpect(status().isOk())
                            .andReturn();
            JsonNode loginJson =
                    objectMapper.readTree(loginResult.getResponse().getContentAsString());
            String accessToken = loginJson.path("data").path("accessToken").asString();
            String refreshToken = loginJson.path("data").path("refreshToken").asString();

            // 2. Rotate once, then reuse the old refresh token to trigger family revocation
            mockMvc.perform(
                            post("/api/v1/auth/refresh")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                    .andExpect(status().isOk());

            mockMvc.perform(
                            post("/api/v1/auth/refresh")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                    .andExpect(status().isUnauthorized());

            // 3. Expired access token on /me
            String expiredAccessToken =
                    accessTokenProvider.generateAccessToken(
                            new AuthenticatedUser(ownerId, "obs_owner", UserRole.OWNER),
                            Instant.now().minusSeconds(1800));
            mockMvc.perform(
                            get("/api/v1/auth/me")
                                    .header(
                                            HttpHeaders.AUTHORIZATION,
                                            "Bearer " + expiredAccessToken))
                    .andExpect(status().isUnauthorized());

            // 4. Exhaust login rate limit (1 valid attempt already consumed, 9 more invalid, 11th
            // -> 429)
            for (int i = 0; i < 9; i++) {
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"username\":\"obs_owner\",\"password\":\"WrongSecretPass!99\"}"))
                        .andExpect(status().isUnauthorized());
            }
            mockMvc.perform(
                            post("/api/v1/auth/login")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"username\":\"obs_owner\",\"password\":\"WrongSecretPass!99\"}"))
                    .andExpect(status().isTooManyRequests());

            // Assert custom security counters incremented
            assertThat(counterCount(AuthServiceMetrics.REFRESH_REUSE_COUNTER))
                    .isEqualTo(reuseBefore + 1.0);
            assertThat(counterCount(AuthServiceMetrics.RATE_LIMIT_REJECTED_COUNTER))
                    .isEqualTo(rateLimitBefore + 1.0);
            assertThat(
                            counterCount(
                                    AuthServiceMetrics.TOKEN_VALIDATION_REJECTED_COUNTER,
                                    AuthServiceMetrics.TAG_ERROR_CODE,
                                    "ERR_TOKEN_EXPIRED"))
                    .isEqualTo(expiredTokenBefore + 1.0);

            // Assert no sensitive material leaked to any log message or MDC entry
            assertThat(listAppender.list).isNotEmpty();
            for (ILoggingEvent event : listAppender.list) {
                String combined = event.getFormattedMessage() + " " + event.getMDCPropertyMap();
                assertThat(combined)
                        .doesNotContain("SuperSecretPass!99")
                        .doesNotContain("WrongSecretPass!99")
                        .doesNotContain(accessToken)
                        .doesNotContain(refreshToken)
                        .doesNotContain(expiredAccessToken);
            }
        } finally {
            appLogger.detachAppender(listAppender);
            listAppender.stop();
        }
    }

    private long timerCount(String name, String operation, String status, String outcome) {
        Timer timer =
                meterRegistry
                        .find(name)
                        .tag(AuthServiceMetrics.TAG_OPERATION, operation)
                        .tag(AuthServiceMetrics.TAG_STATUS, status)
                        .tag(AuthServiceMetrics.TAG_OUTCOME, outcome)
                        .timer();
        return timer != null ? timer.count() : 0L;
    }

    private double counterCount(String name, String... tags) {
        Counter counter = meterRegistry.find(name).tags(tags).counter();
        return counter != null ? counter.count() : 0.0;
    }
}
