package com.cazka.auth.authentication.api.response;

import com.cazka.auth.user.domain.UserRole;
import java.util.UUID;

public class UserSummaryResponse {

    private final UUID id;
    private final String username;
    private final UserRole role;

    public UserSummaryResponse(UUID id, String username, UserRole role) {
        this.id = id;
        this.username = username;
        this.role = role;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public UserRole getRole() {
        return role;
    }
}
