package com.cazka.auth.shared.api;

import java.time.Instant;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ApiErrorResponse {

    private final boolean success = false;
    private final String code;
    private final String message;
    private final List<FieldErrorDetail> errors;
    private final Instant timestamp;

    public static ApiErrorResponse of(String code, String message, Instant timestamp) {
        return new ApiErrorResponse(code, message, null, timestamp);
    }

    public static ApiErrorResponse validationFailed(
            List<FieldErrorDetail> errors, Instant timestamp) {
        return new ApiErrorResponse(
                "ERR_VALIDATION_FAILED", "Validasi input gagal", errors, timestamp);
    }
}
