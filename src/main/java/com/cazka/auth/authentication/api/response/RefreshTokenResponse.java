package com.cazka.auth.authentication.api.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class RefreshTokenResponse {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresInSeconds;

    @Override
    public String toString() {
        return "RefreshTokenResponse{redacted}";
    }
}
