package com.cazka.auth.authentication.application;

public class RefreshResult {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresInSeconds;

    public RefreshResult(String accessToken, String refreshToken, long expiresInSeconds) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresInSeconds = expiresInSeconds;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public long getExpiresInSeconds() {
        return expiresInSeconds;
    }
}
