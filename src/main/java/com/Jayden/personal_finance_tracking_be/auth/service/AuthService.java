package com.Jayden.personal_finance_tracking_be.auth.service;

import com.Jayden.personal_finance_tracking_be.auth.dto.AuthResponse;
import com.Jayden.personal_finance_tracking_be.auth.dto.LoginRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.LogoutRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RefreshTokenRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RegisterRequest;
import com.Jayden.personal_finance_tracking_be.auth.entity.RefreshToken;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_CURRENCY = "MYR";
    private static final String DEFAULT_LANGUAGE = "en";
    private static final Duration REGISTRATION_IDEMPOTENCY_WINDOW = Duration.ofMinutes(10);
    private static final Pattern IDEMPOTENCY_KEY_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public AuthResponse register(RegisterRequest request) {
        return register(request, null);
    }

    /**
     * Registers a new user account. When the client supplies an {@code Idempotency-Key}
     * header and retries after a timeout or transient network drop (e.g., during Cloud Run
     * cold starts), replays matching the same key, email, and password within the replay
     * window return a valid session instead of failing with HTTP 409 Conflict.
     */
    public AuthResponse register(RegisterRequest request, String rawIdempotencyKey) {
        String normalizedEmail = normalizeEmail(request.email());
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);

        try {
            return transactionTemplate.execute(
                    status -> registerInTransaction(request, normalizedEmail, idempotencyKey)
            );
        } catch (DataIntegrityViolationException ex) {
            // Concurrent duplicate registration race (e.g., two identical requests hit in parallel):
            // re-check inside a fresh transaction because the previous transaction rolled back.
            return transactionTemplate.execute(
                    status -> resolveConcurrentRegistrationConflict(request, normalizedEmail, idempotencyKey)
            );
        }
    }

    private AuthResponse registerInTransaction(
            RegisterRequest request,
            String normalizedEmail,
            String idempotencyKey
    ) {
        Optional<User> existingByEmail = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existingByEmail.isPresent()) {
            User existing = existingByEmail.get();
            if (isMatchingIdempotentReplay(existing, idempotencyKey, request.password())) {
                log.info("Replaying idempotent registration for {}", normalizedEmail);
                return issueTokenPair(existing);
            }
            throw new ConflictException("An account with this email already exists");
        }

        if (idempotencyKey != null && userRepository.findByRegistrationRequestId(idempotencyKey).isPresent()) {
            throw new ConflictException("Idempotency-Key has already been used for another registration");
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
                .registrationRequestId(idempotencyKey)
                .build();

        User savedUser = userRepository.saveAndFlush(user);
        return issueTokenPair(savedUser);
    }

    private AuthResponse resolveConcurrentRegistrationConflict(
            RegisterRequest request,
            String normalizedEmail,
            String idempotencyKey
    ) {
        Optional<User> existingByEmail = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existingByEmail.isPresent()) {
            User existing = existingByEmail.get();
            if (isMatchingIdempotentReplay(existing, idempotencyKey, request.password())) {
                log.info("Resolved concurrent idempotent registration for {}", normalizedEmail);
                return issueTokenPair(existing);
            }
            throw new ConflictException("An account with this email already exists");
        }

        if (idempotencyKey != null && userRepository.findByRegistrationRequestId(idempotencyKey).isPresent()) {
            throw new ConflictException("Idempotency-Key has already been used for another registration");
        }

        throw new ConflictException("An account with this email already exists");
    }

    private boolean isMatchingIdempotentReplay(User existing, String idempotencyKey, String rawPassword) {
        if (idempotencyKey == null || existing.getRegistrationRequestId() == null) {
            return false;
        }
        if (!constantTimeEquals(idempotencyKey, existing.getRegistrationRequestId())) {
            return false;
        }
        if (!existing.isActive()) {
            return false;
        }
        Instant createdAt = existing.getCreatedAt();
        if (createdAt == null || createdAt.isBefore(clock.instant().minus(REGISTRATION_IDEMPOTENCY_WINDOW))) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, existing.getPasswordHash());
    }

    private String normalizeIdempotencyKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return null;
        }
        String trimmed = rawKey.trim();
        if (!IDEMPOTENCY_KEY_PATTERN.matcher(trimmed).matches()) {
            throw new BadRequestException("Idempotency-Key must be 8 to 64 URL-safe characters");
        }
        return trimmed;
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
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
