package com.cazka.auth.authentication.api.response;

import com.cazka.auth.user.domain.UserRole;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class CurrentUserResponse {

    private final UUID id;
    private final String username;
    private final UserRole role;

    @JsonProperty("isActive")
    private final boolean isActive;
}
