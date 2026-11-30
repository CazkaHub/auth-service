package com.cazka.auth.authentication.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cazka.auth.audit.application.AuthenticationAuditService;
import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.authentication.application.port.PasswordHasher;
import com.cazka.auth.authentication.application.port.RefreshTokenGenerator;
import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import com.cazka.auth.authentication.domain.RefreshTokenRecord;
import com.cazka.auth.authentication.domain.exception.AccountInactiveException;
import com.cazka.auth.authentication.domain.exception.InvalidCredentialsException;
import com.cazka.auth.authentication.domain.exception.RefreshTokenExpiredException;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import com.cazka.auth.authentication.domain.exception.UserNotFoundException;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import com.cazka.auth.user.domain.UserRole;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthUseCasesUnitTest {

    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock private UserRepository userRepository;
    @Mock private PasswordHasher passwordHasher;
    @Mock private AccessTokenProvider accessTokenProvider;
    @Mock private RefreshTokenGenerator refreshTokenGenerator;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private RefreshTokenFamilyRevoker familyRevoker;
    @Mock private AuthenticationAuditService auditService;

    private SimpleMeterRegistry meterRegistry;
    private LoginUserUseCase loginUseCase;
    private RefreshAccessTokenUseCase refreshUseCase;
    private LogoutUserUseCase logoutUseCase;
    private GetCurrentUserUseCase getCurrentUserUseCase;

    @BeforeEach
    void setUp() {
        AuthProperties authProperties = new AuthProperties();
        meterRegistry = new SimpleMeterRegistry();
        AuthServiceMetrics metrics = new AuthServiceMetrics(meterRegistry);
        loginUseCase =
                new LoginUserUseCase(
                        userRepository,
                        passwordHasher,
                        accessTokenProvider,
                        refreshTokenGenerator,
                        refreshTokenRepository,
                        auditService,
                        authProperties,
                        metrics,
                        clock);
        refreshUseCase =
                new RefreshAccessTokenUseCase(
                        refreshTokenGenerator,
                        refreshTokenRepository,
                        familyRevoker,
                        userRepository,
                        accessTokenProvider,
                        authProperties,
                        metrics,
                        clock);
        logoutUseCase =
                new LogoutUserUseCase(
                        refreshTokenGenerator,
                        refreshTokenRepository,
                        auditService,
                        metrics,
                        clock);
        getCurrentUserUseCase = new GetCurrentUserUseCase(userRepository, metrics);
    }

    @Test
    void loginShouldSucceedForActiveOwnerAndRecordAudit() {
        UUID userId = UUID.randomUUID();
        UserAccount owner =
                new UserAccount(userId, "owner_admin", "hashed-pw", UserRole.OWNER, true, NOW, NOW);

        when(userRepository.findByUsername("owner_admin")).thenReturn(Optional.of(owner));
        when(passwordHasher.matches("secret", "hashed-pw")).thenReturn(true);
        when(accessTokenProvider.generateAccessToken(any(), eq(NOW))).thenReturn("jwt-access");
        when(accessTokenProvider.getAccessTokenTtlSeconds()).thenReturn(900L);
        when(refreshTokenGenerator.generateRawToken()).thenReturn("raw-refresh");
        when(refreshTokenGenerator.hashToken("raw-refresh")).thenReturn("hashed-refresh");

        LoginResult result = loginUseCase.execute("owner_admin", "secret", "127.0.0.1");

        assertThat(result.getAccessToken()).isEqualTo("jwt-access");
        assertThat(result.getRefreshToken()).isEqualTo("raw-refresh");
        assertThat(result.getExpiresInSeconds()).isEqualTo(900L);
        assertThat(result.getUser().getRole()).isEqualTo(UserRole.OWNER);

        verify(refreshTokenRepository).save(any(RefreshTokenRecord.class));
        verify(auditService).recordLogin(userId, "127.0.0.1", NOW);
    }

    @Test
    void loginShouldRejectWrongPasswordWithGenericInvalidCredentials() {
        UserAccount user =
                new UserAccount(
                        UUID.randomUUID(),
                        "operator_1",
                        "hashed-pw",
                        UserRole.OPERATOR,
                        true,
                        NOW,
                        NOW);
        when(userRepository.findByUsername("operator_1")).thenReturn(Optional.of(user));
        when(passwordHasher.matches("wrong", "hashed-pw")).thenReturn(false);

        assertThatThrownBy(() -> loginUseCase.execute("operator_1", "wrong", "127.0.0.1"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginShouldRejectUnknownUsernameWithGenericInvalidCredentials() {
        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginUseCase.execute("unknown", "any", "127.0.0.1"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginShouldRejectInactiveAccount() {
        UserAccount inactive =
                new UserAccount(
                        UUID.randomUUID(),
                        "disabled_user",
                        "hashed-pw",
                        UserRole.OPERATOR,
                        false,
                        NOW,
                        NOW);
        when(userRepository.findByUsername("disabled_user")).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> loginUseCase.execute("disabled_user", "secret", "127.0.0.1"))
                .isInstanceOf(AccountInactiveException.class);
    }

    @Test
    void refreshShouldRotateTokenAndIssueNewAccessToken() {
        UUID userId = UUID.randomUUID();
        UUID tokenId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        RefreshTokenRecord existing =
                new RefreshTokenRecord(
                        tokenId,
                        userId,
                        familyId,
                        "old-hash",
                        NOW.plusSeconds(3600),
                        null,
                        null,
                        NOW.minusSeconds(60));
        UserAccount user =
                new UserAccount(userId, "operator_1", "hashed", UserRole.OPERATOR, true, NOW, NOW);

        when(refreshTokenGenerator.hashToken("old-raw")).thenReturn("old-hash");
        when(refreshTokenRepository.findByTokenHashForUpdate("old-hash"))
                .thenReturn(Optional.of(existing));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(refreshTokenGenerator.generateRawToken()).thenReturn("new-raw");
        when(refreshTokenGenerator.hashToken("new-raw")).thenReturn("new-hash");
        when(accessTokenProvider.generateAccessToken(any(), eq(NOW))).thenReturn("new-jwt");
        when(accessTokenProvider.getAccessTokenTtlSeconds()).thenReturn(900L);

        RefreshResult result = refreshUseCase.execute("old-raw");

        assertThat(result.getAccessToken()).isEqualTo("new-jwt");
        assertThat(result.getRefreshToken()).isEqualTo("new-raw");
        assertThat(result.getExpiresInSeconds()).isEqualTo(900L);
        verify(refreshTokenRepository).save(any(RefreshTokenRecord.class));
        verify(refreshTokenRepository).markRotated(eq(tokenId), eq(NOW), any(UUID.class));
    }

    @Test
    void refreshShouldDetectReuseAndRevokeTokenFamily() {
        UUID familyId = UUID.randomUUID();
        RefreshTokenRecord reused =
                new RefreshTokenRecord(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        familyId,
                        "reused-hash",
                        NOW.plusSeconds(3600),
                        NOW.minusSeconds(10),
                        UUID.randomUUID(),
                        NOW.minusSeconds(120));

        when(refreshTokenGenerator.hashToken("reused-raw")).thenReturn("reused-hash");
        when(refreshTokenRepository.findByTokenHashForUpdate("reused-hash"))
                .thenReturn(Optional.of(reused));

        assertThatThrownBy(() -> refreshUseCase.execute("reused-raw"))
                .isInstanceOf(RefreshTokenExpiredException.class);
        verify(familyRevoker).revokeFamily(familyId, NOW);
    }

    @Test
    void refreshShouldRejectExpiredToken() {
        UUID tokenId = UUID.randomUUID();
        RefreshTokenRecord expired =
                new RefreshTokenRecord(
                        tokenId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "expired-hash",
                        NOW.minusSeconds(5),
                        null,
                        null,
                        NOW.minusSeconds(3600));

        when(refreshTokenGenerator.hashToken("expired-raw")).thenReturn("expired-hash");
        when(refreshTokenRepository.findByTokenHashForUpdate("expired-hash"))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> refreshUseCase.execute("expired-raw"))
                .isInstanceOf(RefreshTokenExpiredException.class);
        verify(refreshTokenRepository).markRevoked(tokenId, NOW);
    }

    @Test
    void logoutShouldRevokeFamilyAndRecordAudit() {
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        RefreshTokenRecord token =
                new RefreshTokenRecord(
                        UUID.randomUUID(),
                        userId,
                        familyId,
                        "token-hash",
                        NOW.plusSeconds(3600),
                        null,
                        null,
                        NOW.minusSeconds(10));

        when(refreshTokenGenerator.hashToken("raw-token")).thenReturn("token-hash");
        when(refreshTokenRepository.findByTokenHashForUpdate("token-hash"))
                .thenReturn(Optional.of(token));

        Instant loggedOutAt = logoutUseCase.execute(userId, "raw-token", "10.0.0.1");

        assertThat(loggedOutAt).isEqualTo(NOW);
        verify(refreshTokenRepository).revokeFamily(familyId, NOW);
        verify(auditService).recordLogout(userId, "10.0.0.1", NOW);
    }

    @Test
    void logoutShouldRejectTokenOwnedByAnotherUser() {
        RefreshTokenRecord otherUserToken =
                new RefreshTokenRecord(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "token-hash",
                        NOW.plusSeconds(3600),
                        null,
                        null,
                        NOW.minusSeconds(10));

        when(refreshTokenGenerator.hashToken("raw-token")).thenReturn("token-hash");
        when(refreshTokenRepository.findByTokenHashForUpdate("token-hash"))
                .thenReturn(Optional.of(otherUserToken));

        assertThatThrownBy(() -> logoutUseCase.execute(UUID.randomUUID(), "raw-token", "10.0.0.1"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void getCurrentUserShouldThrowWhenNotFound() {
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> getCurrentUserUseCase.execute(missingId))
                .isInstanceOf(UserNotFoundException.class);
    }
}
