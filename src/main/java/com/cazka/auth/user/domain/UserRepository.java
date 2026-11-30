package com.cazka.auth.user.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    Optional<UserAccount> findByUsername(String username);

    Optional<UserAccount> findById(UUID id);

    List<UserAccount> findAllOrdered();

    UserAccount save(UserAccount account);

    void deleteById(UUID id);
}
