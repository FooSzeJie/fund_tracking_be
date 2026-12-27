package com.Jayden.personal_finance_tracking_be.admin.service;

import com.Jayden.personal_finance_tracking_be.config.AdminBootstrapProperties;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Idempotent Superadmin seeder that runs across both dev and production profiles
 * when ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD are provided.
 * Safe for concurrent container cold starts (e.g., Cloud Run autoscaling).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrapRunner implements ApplicationRunner {

    private final AdminBootstrapProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            return;
        }
        try {
            seedSuperadmin();
        } catch (DataIntegrityViolationException ex) {
            // Concurrent startup race (e.g., multiple Cloud Run instances cold-starting simultaneously)
            log.info("Superadmin account was concurrently initialized by another instance");
        }
    }

    public void seedSuperadmin() {
        String normalizedEmail = properties.email().trim().toLowerCase(Locale.ROOT);
        Optional<User> existingOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);

        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            boolean changed = false;

            if (existing.getRole() != UserRole.SUPERADMIN) {
                existing.setRole(UserRole.SUPERADMIN);
                changed = true;
            }
            if (!existing.isActive()) {
                existing.setActive(true);
                changed = true;
            }
            if (properties.shouldResetPassword()) {
                existing.setPasswordHash(passwordEncoder.encode(properties.password()));
                changed = true;
            }

            if (changed) {
                userRepository.save(existing);
                log.info("Updated bootstrapped SUPERADMIN account: {}", normalizedEmail);
            }
            return;
        }

        User superadmin = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(properties.password()))
                .displayName(properties.displayName().trim())
                .baseCurrency("MYR")
                .defaultMonthlyRevenue(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                .themeMode(ThemeMode.SYSTEM)
                .language("en")
                .role(UserRole.SUPERADMIN)
                .active(true)
                .build();

        userRepository.saveAndFlush(superadmin);
        log.info("Bootstrapped initial SUPERADMIN account: {}", normalizedEmail);
    }
}
