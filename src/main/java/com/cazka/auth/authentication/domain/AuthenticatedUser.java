package com.cazka.auth.authentication.domain;

import com.cazka.auth.user.domain.UserRole;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;

@Getter
@AllArgsConstructor
public class AuthenticatedUser {

    @NonNull private final UUID id;
    @NonNull private final String username;
    @NonNull private final UserRole role;
}
