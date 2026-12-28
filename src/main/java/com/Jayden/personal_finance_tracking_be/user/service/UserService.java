package com.Jayden.personal_finance_tracking_be.user.service;

import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.revenue.entity.MonthlyRevenue;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.dto.UpdateUserProfileRequest;
import com.Jayden.personal_finance_tracking_be.user.dto.UserProfileResponse;
import com.Jayden.personal_finance_tracking_be.user.entity.SpendingWarningMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.mapper.UserMapper;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final int MAX_HISTORICAL_SNAPSHOT_MONTHS = 120;

    private final UserRepository userRepository;
    private final MonthlyRevenueRepository monthlyRevenueRepository;
    private final ExpenseRepository expenseRepository;
    private final UserMapper userMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return userMapper.toProfileResponse(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID userId, UpdateUserProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (request.displayName() != null) {
            String trimmedName = request.displayName().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("displayName must not be blank");
            }
            user.setDisplayName(trimmedName);
        }

        if (request.baseCurrency() != null) {
            user.setBaseCurrency(request.baseCurrency().trim().toUpperCase(Locale.ROOT));
        }

        if (request.defaultMonthlyRevenue() != null) {
            BigDecimal newDefault = request.defaultMonthlyRevenue().setScale(4, RoundingMode.HALF_UP);
            BigDecimal oldDefault = user.getDefaultMonthlyRevenue();
            if (oldDefault != null && oldDefault.compareTo(newDefault) != 0) {
                preservePastMonthsRevenue(user, oldDefault);
            }
            user.setDefaultMonthlyRevenue(newDefault);
        }

        if (request.themeMode() != null) {
            user.setThemeMode(request.themeMode());
        }

        if (request.language() != null) {
            user.setLanguage(request.language().trim().toLowerCase(Locale.ROOT));
        }

        if (request.spendingWarningMode() != null) {
            SpendingWarningMode mode = request.spendingWarningMode();
            if (mode == SpendingWarningMode.NONE) {
                user.setSpendingWarningMode(SpendingWarningMode.NONE);
                user.setSpendingWarningValue(null);
            } else {
                BigDecimal val = request.spendingWarningValue() != null
                        ? request.spendingWarningValue()
                        : user.getSpendingWarningValue();
                if (val == null || val.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BadRequestException("spendingWarningValue must be greater than 0");
                }
                if (mode == SpendingWarningMode.PERCENT && val.compareTo(new BigDecimal("100")) > 0) {
                    throw new BadRequestException("spendingWarningValue percentage must not exceed 100");
                }
                user.setSpendingWarningMode(mode);
                user.setSpendingWarningValue(val.setScale(4, RoundingMode.HALF_UP));
            }
        } else if (request.spendingWarningValue() != null
                && user.getSpendingWarningMode() != SpendingWarningMode.NONE) {
            BigDecimal val = request.spendingWarningValue();
            if (val.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BadRequestException("spendingWarningValue must be greater than 0");
            }
            if (user.getSpendingWarningMode() == SpendingWarningMode.PERCENT
                    && val.compareTo(new BigDecimal("100")) > 0) {
                throw new BadRequestException("spendingWarningValue percentage must not exceed 100");
            }
            user.setSpendingWarningValue(val.setScale(4, RoundingMode.HALF_UP));
        }

        User saved = userRepository.save(user);
        return userMapper.toProfileResponse(saved);
    }

    /**
     * Snapshots the user's previous default monthly revenue into {@code monthly_revenues}
     * for all past months (earlier than the current month) that do not already have an
     * explicit override, so changing the default revenue only affects the current and future months.
     */
    private void preservePastMonthsRevenue(User user, BigDecimal previousDefault) {
        YearMonth currentMonth = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        YearMonth lastPastMonth = currentMonth.minusMonths(1);

        YearMonth earliestMonth = user.getCreatedAt() != null
                ? YearMonth.from(user.getCreatedAt().atOffset(ZoneOffset.UTC))
                : currentMonth;

        LocalDate earliestExpenseDate = expenseRepository.findEarliestDailyExpenseDate(user.getId());
        if (earliestExpenseDate != null) {
            YearMonth earliestExpenseMonth = YearMonth.from(earliestExpenseDate);
            if (earliestExpenseMonth.isBefore(earliestMonth)) {
                earliestMonth = earliestExpenseMonth;
            }
        }

        YearMonth minAllowedMonth = currentMonth.minusMonths(MAX_HISTORICAL_SNAPSHOT_MONTHS);
        if (earliestMonth.isBefore(minAllowedMonth)) {
            earliestMonth = minAllowedMonth;
        }

        if (earliestMonth.isAfter(lastPastMonth)) {
            return;
        }

        List<String> candidateMonths = new ArrayList<>();
        YearMonth cursor = earliestMonth;
        while (!cursor.isAfter(lastPastMonth)) {
            candidateMonths.add(cursor.toString());
            cursor = cursor.plusMonths(1);
        }

        Set<String> existingMonths = monthlyRevenueRepository
                .findByUserIdAndYearMonthIn(user.getId(), candidateMonths)
                .stream()
                .map(MonthlyRevenue::getYearMonth)
                .collect(Collectors.toSet());

        List<MonthlyRevenue> snapshots = new ArrayList<>();
        for (String yearMonth : candidateMonths) {
            if (!existingMonths.contains(yearMonth)) {
                snapshots.add(MonthlyRevenue.builder()
                        .user(user)
                        .yearMonth(yearMonth)
                        .amount(previousDefault)
                        .currency(user.getBaseCurrency())
                        .note(null)
                        .build());
            }
        }

        if (!snapshots.isEmpty()) {
            monthlyRevenueRepository.saveAll(snapshots);
        }
    }
}
