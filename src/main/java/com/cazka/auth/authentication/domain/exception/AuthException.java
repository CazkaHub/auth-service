package com.cazka.auth.authentication.domain.exception;

public abstract class AuthException extends RuntimeException {

    private final String errorCode;
    private final int httpStatus;

    protected AuthException(String errorCode, int httpStatus, String message) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
