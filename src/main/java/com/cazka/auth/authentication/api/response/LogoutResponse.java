package com.cazka.auth.authentication.api.response;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LogoutResponse {

    private final Instant loggedOutAt;
}
