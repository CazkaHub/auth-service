package com.cazka.auth.authentication.domain.exception;

public class RefreshTokenExpiredException extends AuthException {

    public RefreshTokenExpiredException() {
        super("ERR_REFRESH_TOKEN_EXPIRED", 401, "Refresh token tidak valid atau sudah kedaluwarsa");
    }
}
