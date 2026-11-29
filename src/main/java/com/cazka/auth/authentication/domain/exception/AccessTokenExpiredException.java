package com.cazka.auth.authentication.domain.exception;

public class AccessTokenExpiredException extends AuthException {

    public AccessTokenExpiredException() {
        super("ERR_TOKEN_EXPIRED", 401, "Access token sudah kedaluwarsa");
    }
}
