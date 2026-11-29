package com.cazka.auth.authentication.application;

import com.cazka.auth.user.domain.UserAccount;

public class LoginResult {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresInSeconds;
    private final UserAccount user;

    public LoginResult(
            String accessToken, String refreshToken, long expiresInSeconds, UserAccount user) {
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.expiresInSeconds = expiresInSeconds;
        this.user = user;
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

    public UserAccount getUser() {
        return user;
    }
}
