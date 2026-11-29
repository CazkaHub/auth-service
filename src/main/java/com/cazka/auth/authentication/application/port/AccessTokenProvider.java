package com.cazka.auth.authentication.application.port;

import com.cazka.auth.authentication.domain.AuthenticatedUser;
import java.time.Instant;

public interface AccessTokenProvider {

    String generateAccessToken(AuthenticatedUser user, Instant issuedAt);

    long getAccessTokenTtlSeconds();

    AuthenticatedUser parseAndValidate(String accessToken);
}
