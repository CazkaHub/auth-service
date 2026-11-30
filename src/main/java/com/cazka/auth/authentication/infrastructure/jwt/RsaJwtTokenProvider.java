package com.cazka.auth.authentication.infrastructure.jwt;

import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.exception.AccessTokenExpiredException;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.user.domain.UserRole;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.annotation.PostConstruct;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class RsaJwtTokenProvider implements AccessTokenProvider {

    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLE = "role";

    @Autowired private AuthProperties authProperties;

    private RSAPrivateKey privateKey;
    private RSAPublicKey publicKey;
    private String issuer;
    private long accessTokenTtlSeconds;

    @PostConstruct
    public void init() {
        AuthProperties.Jwt jwt = authProperties.getSecurity().getJwt();
        this.issuer = jwt.getIssuer();
        this.accessTokenTtlSeconds = jwt.getAccessTokenTtlSeconds();
        this.privateKey = parsePrivateKey(jwt.getPrivateKey());
        this.publicKey = parsePublicKey(jwt.getPublicKey());
    }

    @Override
    public String generateAccessToken(AuthenticatedUser user, Instant issuedAt) {
        try {
            Instant expiresAt = issuedAt.plusSeconds(accessTokenTtlSeconds);
            JWTClaimsSet claims =
                    new JWTClaimsSet.Builder()
                            .subject(user.getId().toString())
                            .issuer(issuer)
                            .issueTime(Date.from(issuedAt))
                            .expirationTime(Date.from(expiresAt))
                            .jwtID(UUID.randomUUID().toString())
                            .claim(CLAIM_USERNAME, user.getUsername())
                            .claim(CLAIM_ROLE, user.getRole().name())
                            .build();

            JWSHeader header =
                    new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).build();
            SignedJWT signedJwt = new SignedJWT(header, claims);
            signedJwt.sign(new RSASSASigner(privateKey));
            return signedJwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign RS256 access token", ex);
        }
    }

    @Override
    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    @Override
    public AuthenticatedUser parseAndValidate(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new UnauthorizedException();
        }
        try {
            SignedJWT signedJwt = SignedJWT.parse(accessToken);
            if (!JWSAlgorithm.RS256.equals(signedJwt.getHeader().getAlgorithm())) {
                throw new UnauthorizedException();
            }
            RSASSAVerifier verifier = new RSASSAVerifier(publicKey);
            if (!signedJwt.verify(verifier)) {
                throw new UnauthorizedException();
            }

            JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
            if (issuer != null && !issuer.isBlank() && !issuer.equals(claims.getIssuer())) {
                throw new UnauthorizedException();
            }

            Date expirationTime = claims.getExpirationTime();
            if (expirationTime == null || !expirationTime.toInstant().isAfter(Instant.now())) {
                throw new AccessTokenExpiredException();
            }

            UUID userId = UUID.fromString(claims.getSubject());
            String username = claims.getStringClaim(CLAIM_USERNAME);
            String roleClaim = claims.getStringClaim(CLAIM_ROLE);
            if (username == null || username.isBlank() || roleClaim == null) {
                throw new UnauthorizedException();
            }
            UserRole role = UserRole.valueOf(roleClaim);
            return new AuthenticatedUser(userId, username, role);
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            throw new UnauthorizedException();
        }
    }

    private RSAPrivateKey parsePrivateKey(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalStateException(
                    "Required JWT private key (cazka.security.jwt.private-key) is missing");
        }
        try {
            byte[] decoded = decodePem(pem, "PRIVATE KEY");
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            return (RSAPrivateKey) keyFactory.generatePrivate(new PKCS8EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Invalid RSA PKCS#8 private key configuration for RS256 signing", ex);
        }
    }

    private RSAPublicKey parsePublicKey(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalStateException(
                    "Required JWT public key (cazka.security.jwt.public-key) is missing");
        }
        try {
            byte[] decoded = decodePem(pem, "PUBLIC KEY");
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) keyFactory.generatePublic(new X509EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Invalid RSA X.509 public key configuration for RS256 verification", ex);
        }
    }

    private byte[] decodePem(String pem, String type) {
        String normalized =
                pem.replace("\\n", "\n")
                        .replace("-----BEGIN " + type + "-----", "")
                        .replace("-----END " + type + "-----", "")
                        .replaceAll("\\s+", "");
        return Base64.getDecoder().decode(normalized);
    }
}
