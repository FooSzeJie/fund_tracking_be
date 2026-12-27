package com.Jayden.personal_finance_tracking_be.admin.service;

import com.Jayden.personal_finance_tracking_be.admin.dto.AdminAuthResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminProfileResponse;
import com.Jayden.personal_finance_tracking_be.auth.dto.LoginRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.LogoutRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RefreshTokenRequest;
import com.Jayden.personal_finance_tracking_be.auth.entity.RefreshToken;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.exception.UnauthorizedException;
import com.Jayden.personal_finance_tracking_be.security.ClientApp;
import com.Jayden.personal_finance_tracking_be.security.JwtService;
import com.Jayden.personal_finance_tracking_be.security.UserPrincipal;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final Clock clock;

    @Transactional
    public AdminAuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
            );
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Invalid email or password");
        }

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (user.getRole() != UserRole.SUPERADMIN) {
            throw new ForbiddenException("Superadmin privileges are required to access the dashboard");
        }
        if (!user.isActive()) {
            throw new UnauthorizedException("Account is inactive");
        }

        return issueDashboardTokenPair(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AdminAuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = jwtService.hashRefreshToken(request.refreshToken().trim());
        RefreshToken storedToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        Instant now = clock.instant();
        User user = storedToken.getUser();

        if (storedToken.isRevoked()) {
            log.warn("Admin refresh token reuse detected for user {}; revoking all sessions", user.getId());
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
            throw new UnauthorizedException("Refresh token has already been used or revoked");
        }

        if (user.getRole() != UserRole.SUPERADMIN) {
            throw new ForbiddenException("Superadmin privileges are required to access the dashboard");
        }

        if (!user.isActive()) {
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
            throw new UnauthorizedException("Account is inactive");
        }

        if (storedToken.isExpired(now)) {
            storedToken.setRevokedAt(now);
            refreshTokenRepository.save(storedToken);
            throw new UnauthorizedException("Refresh token has expired");
        }

        storedToken.setRevokedAt(now);
        refreshTokenRepository.save(storedToken);

        return issueDashboardTokenPair(user);
    }

    @Transactional
    public void logout(UUID currentAdminId, LogoutRequest request) {
        Instant now = clock.instant();
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String tokenHash = jwtService.hashRefreshToken(request.refreshToken().trim());
            refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
                if (!token.getUser().getId().equals(currentAdminId)) {
                    throw new ForbiddenException("Refresh token does not belong to the authenticated user");
                }
                if (!token.isRevoked()) {
                    token.setRevokedAt(now);
                    refreshTokenRepository.save(token);
                }
            });
            return;
        }
        refreshTokenRepository.revokeAllActiveByUserId(currentAdminId, now);
    }

    @Transactional(readOnly = true)
    public AdminProfileResponse getCurrentAdmin(UUID currentAdminId) {
        User user = userRepository.findById(currentAdminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin account not found"));
        if (user.getRole() != UserRole.SUPERADMIN) {
            throw new ForbiddenException("Superadmin privileges are required");
        }
        return AdminProfileResponse.from(user);
    }

    private AdminAuthResponse issueDashboardTokenPair(User user) {
        UserPrincipal principal = UserPrincipal.from(user);
        String accessToken = jwtService.generateAccessToken(principal, ClientApp.DASHBOARD);
        String rawRefreshToken = jwtService.generateOpaqueRefreshToken();

        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .tokenHash(jwtService.hashRefreshToken(rawRefreshToken))
                .expiresAt(jwtService.calculateRefreshTokenExpiry())
                .build();
        refreshTokenRepository.save(entity);

        return AdminAuthResponse.bearer(
                accessToken,
                jwtService.getAccessTokenExpiresInSeconds(),
                rawRefreshToken,
                AdminProfileResponse.from(user)
        );
    }
}
