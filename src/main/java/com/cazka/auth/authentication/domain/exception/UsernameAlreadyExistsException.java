package com.cazka.auth.authentication.domain.exception;

public class UsernameAlreadyExistsException extends AuthException {

    public UsernameAlreadyExistsException() {
        super("ERR_USERNAME_TAKEN", 409, "Username sudah digunakan oleh pengguna lain");
    }
}
