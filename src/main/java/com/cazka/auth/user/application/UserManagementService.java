package com.cazka.auth.user.application;

import com.cazka.auth.audit.infrastructure.persistence.SpringDataAuthAuditLogRepository;
import com.cazka.auth.authentication.application.port.PasswordHasher;
import com.cazka.auth.authentication.domain.exception.InvalidCredentialsException;
import com.cazka.auth.authentication.domain.exception.InvalidUserOperationException;
import com.cazka.auth.authentication.domain.exception.UserNotFoundException;
import com.cazka.auth.authentication.domain.exception.UsernameAlreadyExistsException;
import com.cazka.auth.authentication.infrastructure.persistence.refresh_token.SpringDataRefreshTokenRepository;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRepository;
import com.cazka.auth.user.domain.UserRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserManagementService {

    @Autowired private UserRepository userRepository;
    @Autowired private PasswordHasher passwordHasher;
    @Autowired private SpringDataRefreshTokenRepository refreshTokenRepository;
    @Autowired private SpringDataAuthAuditLogRepository auditLogRepository;
    @Autowired private Clock clock;

    @Transactional(readOnly = true)
    public List<UserAccount> listUsers() {
        return userRepository.findAllOrdered();
    }

    @Transactional
    public UserAccount updateMyProfile(UUID userId, String requestedUsername, String fullName) {
        UserAccount existing =
                userRepository.findById(userId).orElseThrow(UserNotFoundException::new);

        String nextUsername =
                requestedUsername != null && !requestedUsername.isBlank()
                        ? requestedUsername.trim()
                        : existing.getUsername();

        if (!nextUsername.equals(existing.getUsername())) {
            userRepository
                    .findByUsername(nextUsername)
                    .filter(u -> !u.getId().equals(userId))
                    .ifPresent(
                            _ -> {
                                throw new UsernameAlreadyExistsException();
                            });
        }

        String nextFullName =
                fullName != null ? (fullName.isBlank() ? null : fullName.trim()) : existing.getFullName();

        UserAccount updated =
                new UserAccount(
                        existing.getId(),
                        nextUsername,
                        nextFullName,
                        existing.getPasswordHash(),
                        existing.getRole(),
                        existing.isActive(),
                        existing.getCreatedAt(),
                        clock.instant());
        return userRepository.save(updated);
    }

    @Transactional
    public void changeMyPassword(UUID userId, String currentPassword, String newPassword) {
        UserAccount existing =
                userRepository.findById(userId).orElseThrow(UserNotFoundException::new);

        if (!passwordHasher.matches(currentPassword, existing.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new InvalidUserOperationException("Password baru minimal 8 karakter");
        }

        Instant now = clock.instant();
        String newHash = passwordHasher.hash(newPassword);
        UserAccount updated =
                new UserAccount(
                        existing.getId(),
                        existing.getUsername(),
                        existing.getFullName(),
                        newHash,
                        existing.getRole(),
                        existing.isActive(),
                        existing.getCreatedAt(),
                        now);
        userRepository.save(updated);
        refreshTokenRepository.revokeAllByUserId(userId, now);
    }

    @Transactional
    public UserAccount createUser(
            String username, String fullName, String rawPassword, UserRole role) {
        String cleanUsername = username.trim();
        if (userRepository.findByUsername(cleanUsername).isPresent()) {
            throw new UsernameAlreadyExistsException();
        }
        if (rawPassword == null || rawPassword.length() < 8) {
            throw new InvalidUserOperationException("Password minimal 8 karakter");
        }

        Instant now = clock.instant();
        String cleanFullName =
                fullName != null && !fullName.isBlank() ? fullName.trim() : null;
        UserAccount account =
                new UserAccount(
                        UUID.randomUUID(),
                        cleanUsername,
                        cleanFullName,
                        passwordHasher.hash(rawPassword),
                        role,
                        true,
                        now,
                        now);
        return userRepository.save(account);
    }

    @Transactional
    public UserAccount updateUserByOwner(
            UUID actorId, UUID targetUserId, UserRole role, Boolean active, String fullName) {
        UserAccount existing =
                userRepository.findById(targetUserId).orElseThrow(UserNotFoundException::new);

        UserRole nextRole = role != null ? role : existing.getRole();
        boolean nextActive = active != null ? active : existing.isActive();

        if (actorId.equals(targetUserId)) {
            if (nextRole != existing.getRole()) {
                throw new InvalidUserOperationException(
                        "Anda tidak dapat mengubah role akun sendiri");
            }
            if (!nextActive) {
                throw new InvalidUserOperationException(
                        "Anda tidak dapat menonaktifkan akun sendiri");
            }
        }

        String nextFullName =
                fullName != null ? (fullName.isBlank() ? null : fullName.trim()) : existing.getFullName();

        Instant now = clock.instant();
        UserAccount updated =
                new UserAccount(
                        existing.getId(),
                        existing.getUsername(),
                        nextFullName,
                        existing.getPasswordHash(),
                        nextRole,
                        nextActive,
                        existing.getCreatedAt(),
                        now);
        UserAccount saved = userRepository.save(updated);

        if (!nextActive || nextRole != existing.getRole()) {
            refreshTokenRepository.revokeAllByUserId(targetUserId, now);
        }
        return saved;
    }

    @Transactional
    public void deleteUserByOwner(UUID actorId, UUID targetUserId) {
        if (actorId.equals(targetUserId)) {
            throw new InvalidUserOperationException("Anda tidak dapat menghapus akun sendiri");
        }
        userRepository.findById(targetUserId).orElseThrow(UserNotFoundException::new);

        refreshTokenRepository.clearReplacementLinksByUserId(targetUserId);
        refreshTokenRepository.deleteAllByUserId(targetUserId);
        auditLogRepository.deleteAllByUserId(targetUserId);
        userRepository.deleteById(targetUserId);
    }
}
