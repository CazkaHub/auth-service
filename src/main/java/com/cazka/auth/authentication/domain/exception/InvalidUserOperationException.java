package com.cazka.auth.authentication.domain.exception;

public class InvalidUserOperationException extends AuthException {

    public InvalidUserOperationException(String message) {
        super("ERR_INVALID_USER_OPERATION", 400, message);
    }
}
