package com.cazka.auth.authentication.domain.exception;

import lombok.Getter;

@Getter
public abstract class AuthException extends RuntimeException {

    private final String errorCode;
    private final int httpStatus;

    protected AuthException(String errorCode, int httpStatus, String message) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }
}
