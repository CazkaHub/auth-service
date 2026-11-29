package com.cazka.auth.authentication.domain.exception;

public class InvalidCredentialsException extends AuthException {

    public InvalidCredentialsException() {
        super("ERR_INVALID_CREDENTIALS", 401, "Username atau password salah");
    }
}
