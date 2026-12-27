package com.Jayden.personal_finance_tracking_be.admin.service;

import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeRateResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminUpdateCategoryRequest;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminUpdatePaymentMethodRequest;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminUpdateUserRequest;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.PlatformUserRecord;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.category.dto.CategoryResponse;
import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.mapper.CategoryMapper;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ConflictException;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeRate;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeRateRepository;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.mapper.PaymentMethodMapper;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminManagementService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CategoryRepository categoryRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ExpenseRepository expenseRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final CategoryMapper categoryMapper;
    private final PaymentMethodMapper paymentMethodMapper;
    private final Clock clock;

    @Transactional
    public PlatformUserRecord updateUser(UUID userId, AdminUpdateUserRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getRole() == UserRole.SUPERADMIN) {
            throw new ForbiddenException("Superadmin accounts cannot be modified from the platform user directory");
        }

        if (request.displayName() != null && !request.displayName().isBlank()) {
            user.setDisplayName(request.displayName().trim());
        }
        if (request.homeCurrency() != null && !request.homeCurrency().isBlank()) {
            user.setBaseCurrency(request.homeCurrency().trim().toUpperCase(Locale.ROOT));
        }
        if (request.language() != null && !request.language().isBlank()) {
            user.setLanguage(request.language().trim().toLowerCase(Locale.ROOT));
        }
        if (request.themeMode() != null) {
            user.setThemeMode(request.themeMode());
        }
        if (request.status() != null && !request.status().isBlank()) {
            boolean nextActive = "ACTIVE".equalsIgnoreCase(request.status());
            boolean wasActive = user.isActive();
            user.setActive(nextActive);
            if (wasActive && !nextActive) {
                refreshTokenRepository.revokeAllActiveByUserId(user.getId(), clock.instant());
            }
        }

        User saved = userRepository.save(user);

        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        LocalDate cutoff30d = today.minusDays(30);
        List<Expense> recentDaily = expenseRepository.findDailyExpensesForUserBetween(
                saved.getId(), cutoff30d, today
        );
        int activeGroups = groupMemberRepository.findMembershipsForUser(saved.getId(), null, false).size();
        Instant lastActive = recentDaily.isEmpty()
                ? (saved.getUpdatedAt() != null ? saved.getUpdatedAt() : saved.getCreatedAt())
                : recentDaily.get(0).getCreatedAt();

        return new PlatformUserRecord(
                saved.getId().toString(),
                saved.getDisplayName(),
                AdminAnalyticsService.maskEmail(saved.getEmail()),
                saved.getBaseCurrency().trim().toUpperCase(Locale.ROOT),
                "zh".equalsIgnoreCase(saved.getLanguage()) ? "zh" : "en",
                saved.getThemeMode().name(),
                recentDaily.size(),
                activeGroups,
                saved.isActive() ? "ACTIVE" : "INACTIVE",
                saved.getCreatedAt().atOffset(ZoneOffset.UTC).toLocalDate().toString(),
                lastActive.atOffset(ZoneOffset.UTC).toLocalDate().toString()
        );
    }

    @Transactional
    public CategoryResponse updateSystemCategory(UUID categoryId, AdminUpdateCategoryRequest request) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        if (!category.isSystem()) {
            throw new ForbiddenException("Only system categories can be edited from the admin console");
        }

        String trimmedName = request.name().trim();
        if (categoryRepository.existsActiveSystemName(trimmedName, category.getId())) {
            throw new ConflictException("A system category with this name already exists");
        }

        category.setName(trimmedName);
        if (request.color() != null && !request.color().isBlank()) {
            category.setColor(request.color().trim());
        }
        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public void deleteOrArchiveSystemCategory(UUID categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        if (!category.isSystem()) {
            throw new ForbiddenException("Only system categories can be managed from the admin console");
        }

        if (expenseRepository.existsByCategoryId(category.getId())) {
            category.setArchived(true);
            categoryRepository.save(category);
        } else {
            categoryRepository.delete(category);
        }
    }

    @Transactional
    public PaymentMethodResponse updateSystemPaymentMethod(
            UUID paymentMethodId,
            AdminUpdatePaymentMethodRequest request
    ) {
        PaymentMethod pm = paymentMethodRepository.findById(paymentMethodId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment method not found"));
        if (!pm.isSystem()) {
            throw new ForbiddenException("Only system payment methods can be edited from the admin console");
        }

        String trimmedName = request.name().trim();
        if (paymentMethodRepository.existsActiveSystemName(trimmedName, pm.getId())) {
            throw new ConflictException("A system payment method with this name already exists");
        }

        pm.setName(trimmedName);
        return paymentMethodMapper.toResponse(paymentMethodRepository.save(pm));
    }

    @Transactional
    public void deleteOrArchiveSystemPaymentMethod(UUID paymentMethodId) {
        PaymentMethod pm = paymentMethodRepository.findById(paymentMethodId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment method not found"));
        if (!pm.isSystem()) {
            throw new ForbiddenException("Only system payment methods can be managed from the admin console");
        }

        if (expenseRepository.existsByPaymentMethodId(pm.getId())) {
            pm.setArchived(true);
            paymentMethodRepository.save(pm);
        } else {
            paymentMethodRepository.delete(pm);
        }
    }

    @Transactional(readOnly = true)
    public List<AdminExchangeRateResponse> listExchangeRates() {
        return exchangeRateRepository.findAll().stream()
                .sorted(Comparator.comparing(ExchangeRate::getFromCurrency)
                        .thenComparing(ExchangeRate::getToCurrency))
                .map(this::toExchangeRateResponse)
                .toList();
    }

    @Transactional
    public AdminExchangeRateResponse upsertExchangeRate(AdminExchangeRateResponse.UpsertRequest request) {
        String from = request.fromCurrency().trim().toUpperCase(Locale.ROOT);
        String to = request.toCurrency() != null && !request.toCurrency().isBlank()
                ? request.toCurrency().trim().toUpperCase(Locale.ROOT)
                : "MYR";
        if (from.equals(to)) {
            throw new BadRequestException("fromCurrency and toCurrency must be different");
        }

        ExchangeRate entity = exchangeRateRepository.findByFromCurrencyAndToCurrency(from, to)
                .orElseGet(() -> ExchangeRate.builder()
                        .fromCurrency(from)
                        .toCurrency(to)
                        .build());

        entity.setRate(request.rate().setScale(8, RoundingMode.HALF_UP));
        entity.setUpdatedAt(clock.instant());
        return toExchangeRateResponse(exchangeRateRepository.save(entity));
    }

    @Transactional
    public void deleteExchangeRate(String fromCurrency, String toCurrency) {
        String from = fromCurrency.trim().toUpperCase(Locale.ROOT);
        String to = toCurrency.trim().toUpperCase(Locale.ROOT);
        ExchangeRate entity = exchangeRateRepository.findByFromCurrencyAndToCurrency(from, to)
                .orElseThrow(() -> new ResourceNotFoundException("Exchange rate not found for " + from + " -> " + to));
        exchangeRateRepository.delete(entity);
    }

    private AdminExchangeRateResponse toExchangeRateResponse(ExchangeRate rate) {
        return new AdminExchangeRateResponse(
                rate.getId(),
                rate.getFromCurrency().trim().toUpperCase(Locale.ROOT),
                rate.getToCurrency().trim().toUpperCase(Locale.ROOT),
                rate.getRate().setScale(6, RoundingMode.HALF_UP),
                rate.getUpdatedAt()
        );
    }
}
