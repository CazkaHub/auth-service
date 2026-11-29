package com.cazka.auth.shared.api;

import java.time.Instant;
import java.util.List;

public class ApiErrorResponse {

    private final boolean success;
    private final String code;
    private final String message;
    private final List<FieldErrorDetail> errors;
    private final Instant timestamp;

    public ApiErrorResponse(
            String code, String message, List<FieldErrorDetail> errors, Instant timestamp) {
        this.success = false;
        this.code = code;
        this.message = message;
        this.errors = errors;
        this.timestamp = timestamp;
    }

    public static ApiErrorResponse of(String code, String message, Instant timestamp) {
        return new ApiErrorResponse(code, message, null, timestamp);
    }

    public static ApiErrorResponse validationFailed(
            List<FieldErrorDetail> errors, Instant timestamp) {
        return new ApiErrorResponse(
                "ERR_VALIDATION_FAILED", "Validasi input gagal", errors, timestamp);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public List<FieldErrorDetail> getErrors() {
        return errors;
    }

    public Instant getTimestamp() {
        return timestamp;
    }
}
