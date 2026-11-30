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
    @NonNull private final String passwordHash;
    @NonNull @ToString.Include private final UserRole role;
    @ToString.Include private final boolean active;
    private final Instant createdAt;
    private final Instant updatedAt;
}
