package com.Jayden.personal_finance_tracking_be.auth.service;

import com.Jayden.personal_finance_tracking_be.auth.dto.ForgotPasswordRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.ForgotPasswordResponse;
import com.Jayden.personal_finance_tracking_be.auth.dto.ResetPasswordRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.ResetPasswordResponse;
import com.Jayden.personal_finance_tracking_be.auth.entity.PasswordResetToken;
import com.Jayden.personal_finance_tracking_be.auth.repository.PasswordResetTokenRepository;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.config.PasswordResetProperties;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private static final String GENERIC_SENT_MESSAGE =
            "If an account exists for that email, a 6-digit verification code has been sent.";
    private static final String INVALID_OR_EXPIRED_MESSAGE =
            "Invalid or expired verification code";

    private final SecureRandom secureRandom = new SecureRandom();
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetEmailSender passwordResetEmailSender;
    private final PasswordResetProperties passwordResetProperties;
    private final Clock clock;

    @Transactional
    public ForgotPasswordResponse requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        int expiresInMinutes = passwordResetProperties.expirationMinutes();

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (userOpt.isEmpty() || !userOpt.get().isActive()) {
            log.debug("Password reset requested for unknown or inactive email; returning generic response");
            return new ForgotPasswordResponse(GENERIC_SENT_MESSAGE, expiresInMinutes);
        }

        User user = userOpt.get();
        Instant now = clock.instant();
        passwordResetTokenRepository.invalidateAllActiveByUserId(user.getId(), now);

        String rawCode = generateSixDigitCode();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .user(user)
                .codeHash(hashCode(user.getId(), rawCode))
                .expiresAt(now.plus(Duration.ofMinutes(expiresInMinutes)))
                .attempts(0)
                .build();
        passwordResetTokenRepository.save(resetToken);

        passwordResetEmailSender.sendPasswordResetCode(
                user.getEmail(),
                user.getDisplayName(),
                rawCode,
                expiresInMinutes,
                user.getLanguage()
        );

        return new ForgotPasswordResponse(GENERIC_SENT_MESSAGE, expiresInMinutes);
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public ResetPasswordResponse resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        Instant now = clock.instant();

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(User::isActive)
                .orElseThrow(() -> new BadRequestException(INVALID_OR_EXPIRED_MESSAGE));

        PasswordResetToken token = passwordResetTokenRepository
                .findFirstByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(user.getId())
                .orElseThrow(() -> new BadRequestException(INVALID_OR_EXPIRED_MESSAGE));

        if (token.isExpired(now)) {
            token.setUsedAt(now);
            passwordResetTokenRepository.save(token);
            throw new BadRequestException("Verification code has expired. Please request a new code.");
        }

        int maxAttempts = passwordResetProperties.maxAttempts();
        if (token.getAttempts() >= maxAttempts) {
            token.setUsedAt(now);
            passwordResetTokenRepository.save(token);
            throw new BadRequestException("Too many failed attempts. Please request a new verification code.");
        }

        String candidateHash = hashCode(user.getId(), request.code().trim());
        boolean matched = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                token.getCodeHash().getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            token.incrementAttempts();
            if (token.getAttempts() >= maxAttempts) {
                token.setUsedAt(now);
                passwordResetTokenRepository.save(token);
                throw new BadRequestException("Too many failed attempts. Please request a new verification code.");
            }
            passwordResetTokenRepository.save(token);
            throw new BadRequestException("Invalid verification code. Please check the 6-digit code and try again.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        token.setUsedAt(now);
        passwordResetTokenRepository.save(token);

        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
        log.info("Password reset completed for user {}; active refresh sessions revoked", user.getId());

        return new ResetPasswordResponse("Password has been reset successfully. You can now sign in.");
    }

    private String generateSixDigitCode() {
        return String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
    }

    private String hashCode(UUID userId, String rawCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String payload = userId + ":" + rawCode;
            byte[] hash = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
