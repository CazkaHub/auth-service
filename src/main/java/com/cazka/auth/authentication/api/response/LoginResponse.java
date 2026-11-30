package com.cazka.auth.authentication.api.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LoginResponse {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresInSeconds;
    private final UserSummaryResponse user;

    @Override
    public String toString() {
        return "LoginResponse{redacted}";
    }
}
