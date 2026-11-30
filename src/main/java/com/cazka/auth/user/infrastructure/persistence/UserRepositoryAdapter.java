package com.cazka.auth.user.infrastructure.persistence;

import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepositoryAdapter implements UserRepository {

    @Autowired private SpringDataUserRepository springDataUserRepository;

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        return springDataUserRepository.findByUsername(username).map(this::toDomain);
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        return springDataUserRepository.findById(id).map(this::toDomain);
    }

    private UserAccount toDomain(UserJpaEntity entity) {
        return new UserAccount(
                entity.getId(),
                entity.getUsername(),
                entity.getPasswordHash(),
                entity.getRole(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
