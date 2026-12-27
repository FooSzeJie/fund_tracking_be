package com.Jayden.personal_finance_tracking_be.auth.service;

import com.Jayden.personal_finance_tracking_be.auth.dto.AuthResponse;
import com.Jayden.personal_finance_tracking_be.auth.dto.LoginRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.LogoutRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RefreshTokenRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RegisterRequest;
import com.Jayden.personal_finance_tracking_be.auth.entity.RefreshToken;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.ConflictException;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.UnauthorizedException;
import com.Jayden.personal_finance_tracking_be.security.JwtService;
import com.Jayden.personal_finance_tracking_be.security.UserPrincipal;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.mapper.UserMapper;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_CURRENCY = "MYR";
    private static final String DEFAULT_LANGUAGE = "en";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final Clock clock;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        String baseCurrency = request.baseCurrency() != null
                ? request.baseCurrency().trim().toUpperCase(Locale.ROOT)
                : DEFAULT_CURRENCY;

        BigDecimal defaultRevenue = request.defaultMonthlyRevenue() != null
                ? request.defaultMonthlyRevenue().setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        ThemeMode themeMode = request.themeMode() != null
                ? request.themeMode()
                : ThemeMode.SYSTEM;

        String language = request.language() != null
                ? request.language().trim().toLowerCase(Locale.ROOT)
                : DEFAULT_LANGUAGE;

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .displayName(request.displayName().trim())
                .baseCurrency(baseCurrency)
                .defaultMonthlyRevenue(defaultRevenue)
                .themeMode(themeMode)
                .language(language)
                .build();

        User savedUser = userRepository.save(user);
        return issueTokenPair(savedUser);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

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

        return issueTokenPair(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = jwtService.hashRefreshToken(request.refreshToken().trim());
        RefreshToken storedToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        Instant now = clock.instant();
        User user = storedToken.getUser();

        if (storedToken.isRevoked()) {
            log.warn("Refresh token reuse detected for user {}; revoking all active sessions", user.getId());
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
            throw new UnauthorizedException("Refresh token has already been used or revoked");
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

        return issueTokenPair(user);
    }

    @Transactional
    public void logout(UUID currentUserId, LogoutRequest request) {
        Instant now = clock.instant();

        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            String tokenHash = jwtService.hashRefreshToken(request.refreshToken().trim());
            refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
                if (!token.getUser().getId().equals(currentUserId)) {
                    throw new ForbiddenException("Refresh token does not belong to the authenticated user");
                }
                if (!token.isRevoked()) {
                    token.setRevokedAt(now);
                    refreshTokenRepository.save(token);
                }
            });
            return;
        }

        refreshTokenRepository.revokeAllActiveByUserId(currentUserId, now);
    }

    private AuthResponse issueTokenPair(User user) {
        UserPrincipal principal = UserPrincipal.from(user);
        String accessToken = jwtService.generateAccessToken(principal);
        String rawRefreshToken = jwtService.generateOpaqueRefreshToken();

        RefreshToken refreshTokenEntity = RefreshToken.builder()
                .user(user)
                .tokenHash(jwtService.hashRefreshToken(rawRefreshToken))
                .expiresAt(jwtService.calculateRefreshTokenExpiry())
                .build();
        refreshTokenRepository.save(refreshTokenEntity);

        return AuthResponse.bearer(
                accessToken,
                jwtService.getAccessTokenExpiresInSeconds(),
                rawRefreshToken,
                userMapper.toProfileResponse(user)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
