package com.cazka.auth.user.api;

import com.cazka.auth.authentication.api.response.CurrentUserResponse;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import com.cazka.auth.shared.api.ApiResponse;
import com.cazka.auth.user.application.UserManagementService;
import com.cazka.auth.user.domain.UserAccount;
import com.cazka.auth.user.domain.UserRole;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class UserManagementController {

    @Autowired private UserManagementService userManagementService;
    @Autowired private Clock clock;

    @PatchMapping("/me")
    public ResponseEntity<ApiResponse<CurrentUserResponse>> updateMyProfile(
            @Valid @RequestBody UpdateProfileRequest request, Authentication authentication) {
        AuthenticatedUser principal = extractPrincipal(authentication);
        UserAccount updated =
                userManagementService.updateMyProfile(
                        principal.getId(), request.getUsername(), request.getFullName());
        CurrentUserResponse data =
                new CurrentUserResponse(
                        updated.getId(),
                        updated.getUsername(),
                        updated.getFullName(),
                        updated.getRole(),
                        updated.isActive());
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "PROFILE_UPDATED", "Profil berhasil diperbarui", data, clock.instant()));
    }

    @PatchMapping("/me/password")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> changeMyPassword(
            @Valid @RequestBody ChangePasswordRequest request, Authentication authentication) {
        AuthenticatedUser principal = extractPrincipal(authentication);
        userManagementService.changeMyPassword(
                principal.getId(), request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "PASSWORD_UPDATED",
                        "Password berhasil diperbarui",
                        Map.of("updated", true),
                        clock.instant()));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<ManagedUserResponse>>> listUsers() {
        List<ManagedUserResponse> users =
                userManagementService.listUsers().stream().map(this::toManagedUser).toList();
        return ResponseEntity.ok(
                ApiResponse.ok("SUCCESS", "Daftar pengguna berhasil diambil", users, clock.instant()));
    }

    @PostMapping("/users")
    public ResponseEntity<ApiResponse<ManagedUserResponse>> createUser(
            @Valid @RequestBody CreateUserRequest request) {
        UserAccount created =
                userManagementService.createUser(
                        request.getUsername(),
                        request.getFullName(),
                        request.getPassword(),
                        request.getRole());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        ApiResponse.ok(
                                "USER_CREATED",
                                "Pengguna baru berhasil ditambahkan",
                                toManagedUser(created),
                                clock.instant()));
    }

    @PatchMapping("/users/{userId}")
    public ResponseEntity<ApiResponse<ManagedUserResponse>> updateUser(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request,
            Authentication authentication) {
        AuthenticatedUser principal = extractPrincipal(authentication);
        UserAccount updated =
                userManagementService.updateUserByOwner(
                        principal.getId(),
                        userId,
                        request.getRole(),
                        request.getActive(),
                        request.getFullName());
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "USER_UPDATED",
                        "Data pengguna berhasil diperbarui",
                        toManagedUser(updated),
                        clock.instant()));
    }

    @DeleteMapping("/users/{userId}")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> deleteUser(
            @PathVariable UUID userId, Authentication authentication) {
        AuthenticatedUser principal = extractPrincipal(authentication);
        userManagementService.deleteUserByOwner(principal.getId(), userId);
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "USER_DELETED",
                        "Pengguna berhasil dihapus",
                        Map.of("deletedUserId", userId),
                        clock.instant()));
    }

    private ManagedUserResponse toManagedUser(UserAccount u) {
        return new ManagedUserResponse(
                u.getId(),
                u.getUsername(),
                u.getFullName(),
                u.getRole(),
                u.isActive(),
                u.getCreatedAt());
    }

    private AuthenticatedUser extractPrincipal(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new UnauthorizedException();
        }
        return principal;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class UpdateProfileRequest {
        @Size(min = 3, max = 50, message = "Username harus antara 3-50 karakter")
        private String username;

        @Size(max = 100, message = "Nama lengkap maksimal 100 karakter")
        private String fullName;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class ChangePasswordRequest {
        @NotBlank(message = "Password saat ini wajib diisi")
        private String currentPassword;

        @NotBlank(message = "Password baru wajib diisi")
        @Size(min = 8, max = 128, message = "Password baru minimal 8 karakter")
        private String newPassword;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class CreateUserRequest {
        @NotBlank(message = "Username wajib diisi")
        @Size(min = 3, max = 50, message = "Username harus antara 3-50 karakter")
        private String username;

        @Size(max = 100, message = "Nama lengkap maksimal 100 karakter")
        private String fullName;

        @NotBlank(message = "Password wajib diisi")
        @Size(min = 8, max = 128, message = "Password minimal 8 karakter")
        private String password;

        @NotNull(message = "Role wajib diisi")
        private UserRole role;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class UpdateUserRequest {
        private UserRole role;

        @JsonProperty("isActive")
        private Boolean active;

        @Size(max = 100, message = "Nama lengkap maksimal 100 karakter")
        private String fullName;
    }

    @Getter
    @AllArgsConstructor
    public static class ManagedUserResponse {
        private final UUID id;
        private final String username;
        private final String fullName;
        private final UserRole role;

        @JsonProperty("isActive")
        private final boolean isActive;

        private final Instant createdAt;
    }
}
