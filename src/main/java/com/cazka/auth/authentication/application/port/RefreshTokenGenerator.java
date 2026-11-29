package com.cazka.auth.authentication.application.port;

public interface RefreshTokenGenerator {

    String generateRawToken();

    String hashToken(String rawToken);
}
