package com.cazka.auth.user.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class UserAccount {

    private final UUID id;
    private final String username;
    private final String passwordHash;
    private final UserRole role;
    private final boolean active;
    private final Instant createdAt;
    private final Instant updatedAt;

    public UserAccount(
            UUID id,
            String username,
            String passwordHash,
            UserRole role,
            boolean active,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.username = Objects.requireNonNull(username, "username must not be null");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        this.role = Objects.requireNonNull(role, "role must not be null");
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public String toString() {
        return "UserAccount{id=" + id + ", role=" + role + ", active=" + active + "}";
    }
}
