package com.Jayden.personal_finance_tracking_be.bootstrap.service;

import com.Jayden.personal_finance_tracking_be.bootstrap.dto.BootstrapResponse;
import com.Jayden.personal_finance_tracking_be.category.dto.CategoryResponse;
import com.Jayden.personal_finance_tracking_be.category.service.CategoryService;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.YearMonthUtils;
import com.Jayden.personal_finance_tracking_be.exchange.dto.ExchangeRatesResponse;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeService;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import com.Jayden.personal_finance_tracking_be.expense.mapper.ExpenseMapper;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.FixedExpenseResponse;
import com.Jayden.personal_finance_tracking_be.fixedexpense.service.FixedExpenseService;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSettlementResponse;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupExpenseSplit;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.service.GroupService;
import com.Jayden.personal_finance_tracking_be.income.dto.IncomeResponse;
import com.Jayden.personal_finance_tracking_be.income.service.IncomeService;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import com.Jayden.personal_finance_tracking_be.paymentmethod.service.PaymentMethodService;
import com.Jayden.personal_finance_tracking_be.revenue.dto.MonthlyRevenueResponse;
import com.Jayden.personal_finance_tracking_be.revenue.service.MonthlyRevenueService;
import com.Jayden.personal_finance_tracking_be.user.dto.UserProfileResponse;
import com.Jayden.personal_finance_tracking_be.user.service.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BootstrapService {

    private final UserService userService;
    private final CategoryService categoryService;
    private final PaymentMethodService paymentMethodService;
    private final GroupService groupService;
    private final GroupExpenseSplitRepository groupExpenseSplitRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseMapper expenseMapper;
    private final MonthlyRevenueService monthlyRevenueService;
    private final FixedExpenseService fixedExpenseService;
    private final IncomeService incomeService;
    private final ExchangeService exchangeService;
    private final Clock clock;

    @Transactional
    public BootstrapResponse loadBootstrap(UUID userId, String rawMonth, String rawApplyMonth) {
        YearMonth currentUtcMonth = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        YearMonth selectedMonth = (rawMonth == null || rawMonth.isBlank())
                ? currentUtcMonth
                : YearMonthUtils.parseOrThrow(rawMonth);
        YearMonth applyMonth = (rawApplyMonth == null || rawApplyMonth.isBlank())
                ? currentUtcMonth
                : YearMonthUtils.parseOrThrow(rawApplyMonth);

        // Idempotently apply active fixed expenses for the active month before loading daily expenses.
        fixedExpenseService.applyForMonth(userId, applyMonth.toString());

        UserProfileResponse profile = userService.getProfile(userId);
        List<CategoryResponse> categories = categoryService.listCategories(userId, false);
        List<PaymentMethodResponse> paymentMethods = paymentMethodService.listPaymentMethods(userId, false);
        List<GroupResponse> groups = groupService.listGroups(userId, null, false);

        List<ExpenseResponse> dailyExpenses = expenseRepository
                .findAllDailyByUserIdWithDetails(userId)
                .stream()
                .map(expense -> expenseMapper.toResponse(expense, List.of()))
                .toList();

        List<UUID> groupIdsWithSpending = groups.stream()
                .filter(g -> g.totalSpent() != null && g.totalSpent().compareTo(BigDecimal.ZERO) > 0)
                .map(GroupResponse::id)
                .toList();

        Map<UUID, List<GroupExpenseSplit>> splitsByExpenseId = new HashMap<>();
        if (!groupIdsWithSpending.isEmpty()) {
            for (GroupExpenseSplit split : groupExpenseSplitRepository.findByExpenseGroupIdIn(groupIdsWithSpending)) {
                splitsByExpenseId
                        .computeIfAbsent(split.getExpense().getId(), ignored -> new ArrayList<>())
                        .add(split);
            }
        }

        List<ExpenseResponse> groupExpenses = groupIdsWithSpending.isEmpty()
                ? List.of()
                : expenseRepository.findAllGroupExpensesByGroupIdsWithDetails(groupIdsWithSpending)
                        .stream()
                        .map(expense -> expenseMapper.toResponse(
                                expense,
                                splitsByExpenseId.getOrDefault(expense.getId(), List.of())
                        ))
                        .toList();

        Map<UUID, GroupSettlementResponse> settlements = new LinkedHashMap<>();
        for (GroupResponse group : groups) {
            if (group.mode() == GroupMode.SHARED) {
                settlements.put(group.id(), groupService.getSettlements(userId, group.id()));
            }
        }

        MonthlyRevenueResponse monthlyRevenue =
                monthlyRevenueService.getForMonth(userId, selectedMonth.toString());
        List<FixedExpenseResponse> fixedExpenses = fixedExpenseService.list(userId);
        List<IncomeResponse> incomes = incomeService.list(userId, null, null);

        ExchangeRatesResponse exchangeRates = null;
        try {
            exchangeRates = exchangeService.getRates(userId, profile.baseCurrency());
        } catch (ResourceNotFoundException ex) {
            log.debug("No FX rates available for base currency {}: {}", profile.baseCurrency(), ex.getMessage());
        }

        return new BootstrapResponse(
                profile,
                categories,
                paymentMethods,
                groups,
                dailyExpenses,
                groupExpenses,
                settlements,
                monthlyRevenue,
                fixedExpenses,
                incomes,
                exchangeRates
        );
    }
}
