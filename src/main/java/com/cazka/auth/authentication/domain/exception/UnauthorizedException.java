package com.cazka.auth.authentication.domain.exception;

public class UnauthorizedException extends AuthException {

    public UnauthorizedException() {
        super("ERR_UNAUTHORIZED", 401, "Token autentikasi tidak valid atau tidak ditemukan");
    }
}
