package com.cazka.auth.authentication.application;

import com.cazka.auth.user.domain.UserAccount;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LoginResult {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresInSeconds;
    private final UserAccount user;
}
