package com.cazka.auth.authentication.domain;

import com.cazka.auth.user.domain.UserRole;
import java.util.Objects;
import java.util.UUID;

public class AuthenticatedUser {

    private final UUID id;
    private final String username;
    private final UserRole role;

    public AuthenticatedUser(UUID id, String username, UserRole role) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.username = Objects.requireNonNull(username, "username must not be null");
        this.role = Objects.requireNonNull(role, "role must not be null");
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
