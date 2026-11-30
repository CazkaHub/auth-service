package com.cazka.auth.shared.api;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ApiResponse<T> {

    private final boolean success;
    private final String code;
    private final String message;
    private final T data;
    private final Instant timestamp;

    public static <T> ApiResponse<T> ok(String code, String message, T data, Instant timestamp) {
        return new ApiResponse<>(true, code, message, data, timestamp);
    }
}
