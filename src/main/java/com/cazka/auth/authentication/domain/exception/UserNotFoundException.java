package com.cazka.auth.authentication.domain.exception;

public class UserNotFoundException extends AuthException {

    public UserNotFoundException() {
        super("ERR_USER_NOT_FOUND", 404, "Pengguna tidak ditemukan");
    }
}
