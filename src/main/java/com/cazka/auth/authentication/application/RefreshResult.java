package com.cazka.auth.authentication.application;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class RefreshResult {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresInSeconds;
}
