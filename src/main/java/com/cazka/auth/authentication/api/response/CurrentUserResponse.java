package com.cazka.auth.authentication.api.response;

import com.cazka.auth.user.domain.UserRole;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public class CurrentUserResponse {

    private final UUID id;
    private final String username;
    private final UserRole role;
    private final boolean isActive;

    public CurrentUserResponse(UUID id, String username, UserRole role, boolean isActive) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.isActive = isActive;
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

    @JsonProperty("isActive")
    public boolean isActive() {
        return isActive;
    }
}
