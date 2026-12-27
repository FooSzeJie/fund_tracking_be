package com.Jayden.personal_finance_tracking_be.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.Jayden.personal_finance_tracking_be.admin.service.AdminBootstrapRunner;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.AdminBootstrapProperties;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
class AdminBootstrapRunnerTest {

    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private GroupExpenseSplitRepository splitRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private GroupMemberRepository groupMemberRepository;
    @Autowired private FinanceGroupRepository financeGroupRepository;
    @Autowired private MonthlyRevenueRepository monthlyRevenueRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PaymentMethodRepository paymentMethodRepository;

    @BeforeEach
    void cleanDatabase() {
        splitRepository.deleteAll();
        expenseRepository.deleteAll();
        groupMemberRepository.deleteAll();
        financeGroupRepository.deleteAll();
        monthlyRevenueRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        categoryRepository.deleteAll(categoryRepository.findAll().stream().filter(c -> !c.isSystem()).toList());
        paymentMethodRepository.deleteAll(paymentMethodRepository.findAll().stream().filter(pm -> !pm.isSystem()).toList());
        userRepository.deleteAll();
    }

    @Test
    void seedsSuperadminIdempotentlyAndDoesNotOverwritePasswordUnlessRequested() {
        AdminBootstrapProperties props = new AdminBootstrapProperties(
                true,
                "admin@jaydenfinance.my",
                "Admin@123",
                "Jayden (Superadmin)",
                false
        );
        AdminBootstrapRunner runner = new AdminBootstrapRunner(props, userRepository, passwordEncoder);

        // First boot seeds the Superadmin account
        runner.run(new DefaultApplicationArguments());

        User seeded = userRepository.findByEmailIgnoreCase("admin@jaydenfinance.my").orElseThrow();
        assertThat(seeded.getRole()).isEqualTo(UserRole.SUPERADMIN);
        assertThat(seeded.isActive()).isTrue();
        assertThat(seeded.getDisplayName()).isEqualTo("Jayden (Superadmin)");
        assertThat(passwordEncoder.matches("Admin@123", seeded.getPasswordHash())).isTrue();

        // Simulate subsequent boot with a different password while resetPassword=false -> preserves original password
        AdminBootstrapRunner secondRunner = new AdminBootstrapRunner(
                new AdminBootstrapProperties(true, "admin@jaydenfinance.my", "DifferentPass!99", "Jayden", false),
                userRepository,
                passwordEncoder
        );
        secondRunner.run(new DefaultApplicationArguments());

        User unchanged = userRepository.findByEmailIgnoreCase("admin@jaydenfinance.my").orElseThrow();
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(passwordEncoder.matches("Admin@123", unchanged.getPasswordHash())).isTrue();

        // Explicit resetPassword=true updates the password hash
        AdminBootstrapRunner resetRunner = new AdminBootstrapRunner(
                new AdminBootstrapProperties(true, "admin@jaydenfinance.my", "NewStrongPass!99", "Jayden", true),
                userRepository,
                passwordEncoder
        );
        resetRunner.run(new DefaultApplicationArguments());

        User updated = userRepository.findByEmailIgnoreCase("admin@jaydenfinance.my").orElseThrow();
        assertThat(passwordEncoder.matches("NewStrongPass!99", updated.getPasswordHash())).isTrue();
    }

    @Test
    void promotesExistingInactiveRegularUserToActiveSuperadmin() {
        userRepository.save(User.builder()
                .email("admin@jaydenfinance.my")
                .passwordHash(passwordEncoder.encode("ExistingPass123!"))
                .displayName("Existing User")
                .baseCurrency("MYR")
                .defaultMonthlyRevenue(BigDecimal.ZERO)
                .themeMode(ThemeMode.SYSTEM)
                .language("en")
                .role(UserRole.USER)
                .active(false)
                .build());

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                new AdminBootstrapProperties(true, "admin@jaydenfinance.my", "Admin@123", "Jayden", false),
                userRepository,
                passwordEncoder
        );
        runner.run(new DefaultApplicationArguments());

        User promoted = userRepository.findByEmailIgnoreCase("admin@jaydenfinance.my").orElseThrow();
        assertThat(promoted.getRole()).isEqualTo(UserRole.SUPERADMIN);
        assertThat(promoted.isActive()).isTrue();
        assertThat(passwordEncoder.matches("ExistingPass123!", promoted.getPasswordHash())).isTrue();
    }

    @Test
    void skipsWhenDisabledOrUnconfigured() {
        AdminBootstrapRunner disabled = new AdminBootstrapRunner(
                new AdminBootstrapProperties(false, "admin@jaydenfinance.my", "Admin@123", "Jayden", false),
                userRepository,
                passwordEncoder
        );
        disabled.run(new DefaultApplicationArguments());
        assertThat(userRepository.count()).isZero();

        AdminBootstrapRunner unconfigured = new AdminBootstrapRunner(
                new AdminBootstrapProperties(true, "", "", "Jayden", false),
                userRepository,
                passwordEncoder
        );
        unconfigured.run(new DefaultApplicationArguments());
        assertThat(userRepository.count()).isZero();
    }
}
