package com.cazka.auth.authentication.api.response;

import com.cazka.auth.user.domain.UserRole;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class UserSummaryResponse {

    private final UUID id;
    private final String username;
    private final UserRole role;
}
