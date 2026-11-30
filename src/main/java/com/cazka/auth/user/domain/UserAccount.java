package com.cazka.auth.user.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.ToString;

@Getter
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class UserAccount {

    @NonNull @ToString.Include private final UUID id;
    @NonNull private final String username;
    private final String fullName;
    @NonNull private final String passwordHash;
    @NonNull @ToString.Include private final UserRole role;
    @ToString.Include private final boolean active;
    private final Instant createdAt;
    private final Instant updatedAt;

    public UserAccount(
            @NonNull UUID id,
            @NonNull String username,
            @NonNull String passwordHash,
            @NonNull UserRole role,
            boolean active,
            Instant createdAt,
            Instant updatedAt) {
        this(id, username, null, passwordHash, role, active, createdAt, updatedAt);
    }
}
