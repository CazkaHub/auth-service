package com.cazka.auth.authentication.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.exception.AccessTokenExpiredException;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import com.cazka.auth.authentication.infrastructure.jwt.RsaJwtTokenProvider;
import com.cazka.auth.authentication.infrastructure.password.Argon2PasswordHasher;
import com.cazka.auth.authentication.infrastructure.token.SecureRefreshTokenGenerator;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.support.TestRsaKeySupport;
import com.cazka.auth.user.domain.UserRole;
import java.security.KeyPair;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class Argon2AndRsaJwtTest {

    @Test
    void argon2HasherShouldEncodeAndVerifyPasswords() {
        AuthProperties props = new AuthProperties();
        props.getAuth().getArgon2().setMemoryKb(4096);
        props.getAuth().getArgon2().setIterations(1);
        Argon2PasswordHasher hasher = new Argon2PasswordHasher();
        ReflectionTestUtils.setField(hasher, "authProperties", props);
        hasher.init();

        String hash = hasher.hash("StrongPassword123!");
        assertThat(hash).startsWith("$argon2id$");
        assertThat(hash).doesNotContain("StrongPassword123!");
        assertThat(hasher.matches("StrongPassword123!", hash)).isTrue();
        assertThat(hasher.matches("WrongPassword", hash)).isFalse();
    }

    @Test
    void rsaJwtTokenProviderShouldSignVerifyRejectExpiredAndRejectWrongKey() {
        KeyPair keyPair = TestRsaKeySupport.generateRsaKeyPair();
        AuthProperties props = buildJwtProperties(keyPair);
        RsaJwtTokenProvider provider = createJwtProvider(props);

        UUID userId = UUID.randomUUID();
        AuthenticatedUser user = new AuthenticatedUser(userId, "owner_admin", UserRole.OWNER);

        String token = provider.generateAccessToken(user, Instant.now());
        AuthenticatedUser parsed = provider.parseAndValidate(token);

        assertThat(parsed.getId()).isEqualTo(userId);
        assertThat(parsed.getUsername()).isEqualTo("owner_admin");
        assertThat(parsed.getRole()).isEqualTo(UserRole.OWNER);

        // Expired token must throw AccessTokenExpiredException
        String expiredToken = provider.generateAccessToken(user, Instant.now().minusSeconds(1200));
        assertThatThrownBy(() -> provider.parseAndValidate(expiredToken))
                .isInstanceOf(AccessTokenExpiredException.class);

        // Wrong verification key must throw UnauthorizedException
        KeyPair otherKeyPair = TestRsaKeySupport.generateRsaKeyPair();
        RsaJwtTokenProvider otherProvider = createJwtProvider(buildJwtProperties(otherKeyPair));
        assertThatThrownBy(() -> otherProvider.parseAndValidate(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refreshTokenGeneratorShouldProduceOpaqueTokenAndSha256Hash() {
        SecureRefreshTokenGenerator generator = new SecureRefreshTokenGenerator();
        String token1 = generator.generateRawToken();
        String token2 = generator.generateRawToken();

        assertThat(token1).isNotBlank().isNotEqualTo(token2);
        String hash = generator.hashToken(token1);
        assertThat(hash).hasSize(64).matches("^[0-9a-f]{64}$");
        assertThat(generator.hashToken(token1)).isEqualTo(hash);
    }

    private RsaJwtTokenProvider createJwtProvider(AuthProperties props) {
        RsaJwtTokenProvider provider = new RsaJwtTokenProvider();
        ReflectionTestUtils.setField(provider, "authProperties", props);
        provider.init();
        return provider;
    }

    private AuthProperties buildJwtProperties(KeyPair keyPair) {
        AuthProperties props = new AuthProperties();
        props.getSecurity().getJwt().setIssuer("cazka-auth-service");
        props.getSecurity().getJwt().setAccessTokenTtlSeconds(900);
        props.getSecurity().getJwt().setPrivateKey(TestRsaKeySupport.toPrivateKeyPem(keyPair));
        props.getSecurity().getJwt().setPublicKey(TestRsaKeySupport.toPublicKeyPem(keyPair));
        return props;
    }
}
