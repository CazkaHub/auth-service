package com.cazka.auth.authentication.domain.exception;

public class AccountInactiveException extends AuthException {

    public AccountInactiveException() {
        super("ERR_ACCOUNT_INACTIVE", 403, "Akun dinonaktifkan");
    }
}
