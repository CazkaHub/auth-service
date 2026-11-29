package com.cazka.auth.user.domain;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    Optional<UserAccount> findByUsername(String username);

    Optional<UserAccount> findById(UUID id);
}
