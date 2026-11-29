package com.cazka.auth.authentication.api.response;

import java.time.Instant;

public class LogoutResponse {

    private final Instant loggedOutAt;

    public LogoutResponse(Instant loggedOutAt) {
        this.loggedOutAt = loggedOutAt;
    }

    public Instant getLoggedOutAt() {
        return loggedOutAt;
    }
}
