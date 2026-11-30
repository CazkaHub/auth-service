package com.cazka.auth.user.infrastructure.persistence;

import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import java.util.List;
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

    @Override
    public List<UserAccount> findAllOrdered() {
        return springDataUserRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public UserAccount save(UserAccount account) {
        UserJpaEntity saved = springDataUserRepository.saveAndFlush(toEntity(account));
        return toDomain(saved);
    }

    @Override
    public void deleteById(UUID id) {
        springDataUserRepository.deleteById(id);
        springDataUserRepository.flush();
    }

    private UserJpaEntity toEntity(UserAccount account) {
        return new UserJpaEntity(
                account.getId(),
                account.getUsername(),
                account.getFullName(),
                account.getPasswordHash(),
                account.getRole(),
                account.isActive(),
                account.getCreatedAt(),
                account.getUpdatedAt());
    }

    private UserAccount toDomain(UserJpaEntity entity) {
        return new UserAccount(
                entity.getId(),
                entity.getUsername(),
                entity.getFullName(),
                entity.getPasswordHash(),
                entity.getRole(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
