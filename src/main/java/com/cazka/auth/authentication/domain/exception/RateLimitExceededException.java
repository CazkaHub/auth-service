package com.cazka.auth.authentication.domain.exception;

public class RateLimitExceededException extends AuthException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super(
                "ERR_RATE_LIMIT_EXCEEDED",
                429,
                "Terlalu banyak percobaan login. Silakan coba lagi nanti");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
