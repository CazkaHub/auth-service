package com.cazka.auth.authentication.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cazka.auth.audit.domain.AuthAuditAction;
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
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
class AuthIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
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
        UUID inactiveId = UUID.randomUUID();

        userRepository.save(
                new UserJpaEntity(
                        ownerId,
                        "owner_admin",
                        passwordHasher.hash("OwnerPass123!"),
                        UserRole.OWNER,
                        true,
                        now,
                        now));
        userRepository.save(
                new UserJpaEntity(
                        inactiveId,
                        "inactive_op",
                        passwordHasher.hash("OpPass123!"),
                        UserRole.OPERATOR,
                        false,
                        now,
                        now));
    }

    @Test
    void fullAuthFlowLoginMeRefreshRotationReuseDetectionAndLogout() throws Exception {
        String requestId = "req-auth-e2e-001";

        // 1. Login (API-AUTH-01)
        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("X-Request-Id", requestId)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"username\":\"owner_admin\",\"password\":\"OwnerPass123!\"}"))
                        .andExpect(status().isOk())
                        .andExpect(header().string("X-Request-Id", requestId))
                        .andExpect(jsonPath("$.success").value(true))
                        .andExpect(jsonPath("$.code").value("LOGIN_SUCCESS"))
                        .andExpect(jsonPath("$.data.expiresInSeconds").value(900))
                        .andExpect(jsonPath("$.data.user.id").value(ownerId.toString()))
                        .andExpect(jsonPath("$.data.user.username").value("owner_admin"))
                        .andExpect(jsonPath("$.data.user.role").value("OWNER"))
                        .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist())
                        .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.path("data").path("accessToken").asString();
        String refreshToken = loginJson.path("data").path("refreshToken").asString();
        assertThat(accessToken).isNotBlank();
        assertThat(refreshToken).isNotBlank();

        // 2. Current user profile (API-AUTH-04)
        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.id").value(ownerId.toString()))
                .andExpect(jsonPath("$.data.username").value("owner_admin"))
                .andExpect(jsonPath("$.data.role").value("OWNER"))
                .andExpect(jsonPath("$.data.isActive").value(true));

        // 3. Refresh token (API-AUTH-02) - even if frontend accidentally sends stale Authorization
        MvcResult refreshResult =
                mockMvc.perform(
                                post("/api/v1/auth/refresh")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer stale.invalid")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.success").value(true))
                        .andExpect(jsonPath("$.code").value("TOKEN_REFRESHED"))
                        .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                        .andExpect(jsonPath("$.data.expiresInSeconds").value(900))
                        .andReturn();

        JsonNode refreshJson =
                objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String rotatedRefreshToken = refreshJson.path("data").path("refreshToken").asString();
        assertThat(rotatedRefreshToken).isNotBlank().isNotEqualTo(refreshToken);

        // 4. Reusing already-rotated refresh token must be rejected & revoke entire family
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_REFRESH_TOKEN_EXPIRED"));

        // Because family was revoked on reuse detection, rotatedRefreshToken must also fail!
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + rotatedRefreshToken + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR_REFRESH_TOKEN_EXPIRED"));

        // 5. Login again, refresh once, then Logout using the rotated refresh token (API-AUTH-03)
        MvcResult secondLogin =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"username\":\"owner_admin\",\"password\":\"OwnerPass123!\"}"))
                        .andExpect(status().isOk())
                        .andReturn();

        JsonNode secondJson = objectMapper.readTree(secondLogin.getResponse().getContentAsString());
        String secondAccess = secondJson.path("data").path("accessToken").asString();
        String secondRefresh = secondJson.path("data").path("refreshToken").asString();

        mockMvc.perform(
                        post("/api/v1/auth/logout")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + secondAccess)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("LOGOUT_SUCCESS"))
                .andExpect(jsonPath("$.data.loggedOutAt").isNotEmpty());

        // Refresh after logout must fail
        mockMvc.perform(
                        post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR_REFRESH_TOKEN_EXPIRED"));

        // Audit logs must contain LOGIN and LOGOUT records
        assertThat(auditLogRepository.findAll())
                .extracting("action")
                .contains(AuthAuditAction.LOGIN, AuthAuditAction.LOGOUT);
    }

    @Test
    void loginShouldReturnContractErrorsForInvalidInactiveAndBlankFields() throws Exception {
        // Wrong password
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"owner_admin\",\"password\":\"Wrong!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_INVALID_CREDENTIALS"));

        // Inactive user
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"username\":\"inactive_op\",\"password\":\"OpPass123!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_ACCOUNT_INACTIVE"));

        // Blank fields
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void loginShouldEnforceRateLimitWith429AndRetryAfterHeader() throws Exception {
        // Default maxAttempts in test is 10 per 60s
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(
                            post("/api/v1/auth/login")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"username\":\"owner_admin\",\"password\":\"Wrong!\"}"))
                    .andExpect(status().isUnauthorized());
        }

        // 11th attempt must be rate-limited
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"owner_admin\",\"password\":\"Wrong!\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ERR_RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void meShouldReturnTokenExpiredAndUnauthorizedProperly() throws Exception {
        // Missing token -> 401 ERR_UNAUTHORIZED
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR_UNAUTHORIZED"));

        // Expired token -> 401 ERR_TOKEN_EXPIRED
        String expiredAccessToken =
                accessTokenProvider.generateAccessToken(
                        new AuthenticatedUser(ownerId, "owner_admin", UserRole.OWNER),
                        Instant.now().minusSeconds(1800));
        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredAccessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR_TOKEN_EXPIRED"));
    }
}
