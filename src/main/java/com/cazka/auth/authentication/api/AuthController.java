package com.cazka.auth.authentication.api;

import com.cazka.auth.authentication.api.request.LoginRequest;
import com.cazka.auth.authentication.api.request.RefreshTokenRequest;
import com.cazka.auth.authentication.api.response.CurrentUserResponse;
import com.cazka.auth.authentication.api.response.LoginResponse;
import com.cazka.auth.authentication.api.response.LogoutResponse;
import com.cazka.auth.authentication.api.response.RefreshTokenResponse;
import com.cazka.auth.authentication.api.response.UserSummaryResponse;
import com.cazka.auth.authentication.application.GetCurrentUserUseCase;
import com.cazka.auth.authentication.application.LoginResult;
import com.cazka.auth.authentication.application.LoginUserUseCase;
import com.cazka.auth.authentication.application.LogoutUserUseCase;
import com.cazka.auth.authentication.application.RefreshAccessTokenUseCase;
import com.cazka.auth.authentication.application.RefreshResult;
import com.cazka.auth.authentication.domain.AuthenticatedUser;
import com.cazka.auth.authentication.domain.exception.UnauthorizedException;
import com.cazka.auth.authentication.infrastructure.ratelimit.LoginRateLimiter;
import com.cazka.auth.shared.api.ApiResponse;
import com.cazka.auth.shared.config.AuthProperties;
import com.cazka.auth.user.domain.UserAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final LoginUserUseCase loginUserUseCase;
    private final RefreshAccessTokenUseCase refreshAccessTokenUseCase;
    private final LogoutUserUseCase logoutUserUseCase;
    private final GetCurrentUserUseCase getCurrentUserUseCase;
    private final LoginRateLimiter loginRateLimiter;
    private final AuthProperties authProperties;
    private final Clock clock;

    public AuthController(
            LoginUserUseCase loginUserUseCase,
            RefreshAccessTokenUseCase refreshAccessTokenUseCase,
            LogoutUserUseCase logoutUserUseCase,
            GetCurrentUserUseCase getCurrentUserUseCase,
            LoginRateLimiter loginRateLimiter,
            AuthProperties authProperties,
            Clock clock) {
        this.loginUserUseCase = loginUserUseCase;
        this.refreshAccessTokenUseCase = refreshAccessTokenUseCase;
        this.logoutUserUseCase = logoutUserUseCase;
        this.getCurrentUserUseCase = getCurrentUserUseCase;
        this.loginRateLimiter = loginRateLimiter;
        this.authProperties = authProperties;
        this.clock = clock;
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        loginRateLimiter.checkAndRecordAttempt(clientIp);
        LoginResult result =
                loginUserUseCase.execute(request.getUsername(), request.getPassword(), clientIp);
        UserAccount user = result.getUser();
        LoginResponse data =
                new LoginResponse(
                        result.getAccessToken(),
                        result.getRefreshToken(),
                        result.getExpiresInSeconds(),
                        new UserSummaryResponse(user.getId(), user.getUsername(), user.getRole()));
        return ResponseEntity.ok(
                ApiResponse.ok("LOGIN_SUCCESS", "Login berhasil", data, clock.instant()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<RefreshTokenResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request) {
        RefreshResult result = refreshAccessTokenUseCase.execute(request.getRefreshToken());
        RefreshTokenResponse data =
                new RefreshTokenResponse(
                        result.getAccessToken(),
                        result.getRefreshToken(),
                        result.getExpiresInSeconds());
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "TOKEN_REFRESHED", "Token berhasil diperbarui", data, clock.instant()));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<LogoutResponse>> logout(
            @Valid @RequestBody RefreshTokenRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        AuthenticatedUser principal = extractPrincipal(authentication);
        Instant loggedOutAt =
                logoutUserUseCase.execute(
                        principal.getId(), request.getRefreshToken(), resolveClientIp(httpRequest));
        LogoutResponse data = new LogoutResponse(loggedOutAt);
        return ResponseEntity.ok(
                ApiResponse.ok("LOGOUT_SUCCESS", "Berhasil keluar dari sistem", data, loggedOutAt));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<CurrentUserResponse>> me(Authentication authentication) {
        AuthenticatedUser principal = extractPrincipal(authentication);
        UserAccount user = getCurrentUserUseCase.execute(principal.getId());
        CurrentUserResponse data =
                new CurrentUserResponse(
                        user.getId(), user.getUsername(), user.getRole(), user.isActive());
        return ResponseEntity.ok(
                ApiResponse.ok("SUCCESS", "Profil pengguna ditemukan", data, clock.instant()));
    }

    private AuthenticatedUser extractPrincipal(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new UnauthorizedException();
        }
        return principal;
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (authProperties.getAuth().isTrustForwardedHeaders()) {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                int commaIdx = forwardedFor.indexOf(',');
                return (commaIdx > 0 ? forwardedFor.substring(0, commaIdx) : forwardedFor).trim();
            }
        }
        return request.getRemoteAddr();
    }
}
