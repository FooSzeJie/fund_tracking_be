package com.Jayden.personal_finance_tracking_be.report.service;

import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.common.util.YearMonthUtils;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.income.entity.Income;
import com.Jayden.personal_finance_tracking_be.income.repository.IncomeRepository;
import com.Jayden.personal_finance_tracking_be.report.dto.MonthlyCategoryDetailResponse;
import com.Jayden.personal_finance_tracking_be.report.dto.MonthlySummaryResponse;
import com.Jayden.personal_finance_tracking_be.report.dto.MonthlyTrendsResponse;
import com.Jayden.personal_finance_tracking_be.report.mapper.ReportMapper;
import com.Jayden.personal_finance_tracking_be.revenue.entity.MonthlyRevenue;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monthly review & category drill-down strictly aggregates DAILY spending only.
 * Travel / special-situation GROUP expenses are completely separated.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final int MIN_TREND_MONTHS = 1;
    private static final int MAX_TREND_MONTHS = 24;

    private final UserRepository userRepository;
    private final MonthlyRevenueRepository monthlyRevenueRepository;
    private final ExpenseRepository expenseRepository;
    private final IncomeRepository incomeRepository;
    private final CategoryRepository categoryRepository;
    private final ReportMapper reportMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MonthlySummaryResponse getMonthlySummary(UUID userId, String rawMonth) {
        YearMonth targetMonth = resolveMonthOrCurrent(rawMonth);
        String monthKey = targetMonth.toString();

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Optional<MonthlyRevenue> override = monthlyRevenueRepository.findByUserIdAndYearMonth(userId, monthKey);
        boolean isDefaultRevenue = override.isEmpty();
        BigDecimal baseRevenue = override.map(MonthlyRevenue::getAmount).orElse(user.getDefaultMonthlyRevenue());

        List<Income> monthIncomes = incomeRepository.findByUserIdAndIncomeDateBetweenOrderByIncomeDateDescCreatedAtDesc(
                userId,
                targetMonth.atDay(1),
                targetMonth.atEndOfMonth()
        );
        BigDecimal extraIncomeRaw = monthIncomes.stream()
                .map(Income::getBaseAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal revenue = MoneyUtils.toDisplayScale(baseRevenue.add(extraIncomeRaw));

        List<Expense> dailyExpenses = expenseRepository.findDailyExpensesForUserBetween(
                userId,
                targetMonth.atDay(1),
                targetMonth.atEndOfMonth()
        );

        BigDecimal totalSpendingRaw = BigDecimal.ZERO;
        Map<UUID, CategoryAggregate> byCategory = new LinkedHashMap<>();

        for (Expense expense : dailyExpenses) {
            BigDecimal baseAmount = expense.getBaseAmount();
            totalSpendingRaw = totalSpendingRaw.add(baseAmount);

            Category category = expense.getCategory();
            byCategory.computeIfAbsent(category.getId(), ignored -> new CategoryAggregate(category))
                    .add(baseAmount);
        }

        BigDecimal totalSpending = MoneyUtils.toDisplayScale(totalSpendingRaw);
        BigDecimal totalSaved = revenue.subtract(totalSpending);
        BigDecimal savingsRate = MoneyUtils.percentage(totalSaved, revenue);

        BigDecimal totalForPct = totalSpendingRaw;
        List<MonthlySummaryResponse.CategoryBreakdownItem> breakdown = byCategory.values().stream()
                .sorted(Comparator.comparing((CategoryAggregate a) -> a.total).reversed())
                .map(agg -> new MonthlySummaryResponse.CategoryBreakdownItem(
                        agg.category.getId(),
                        agg.category.getName(),
                        agg.category.getIcon(),
                        agg.category.getColor(),
                        MoneyUtils.toDisplayScale(agg.total),
                        agg.count,
                        MoneyUtils.percentage(agg.total, totalForPct)
                ))
                .toList();

        return new MonthlySummaryResponse(
                monthKey,
                user.getBaseCurrency(),
                revenue,
                isDefaultRevenue,
                totalSpending,
                totalSaved,
                savingsRate,
                breakdown
        );
    }

    @Transactional(readOnly = true)
    public MonthlyCategoryDetailResponse getMonthlyCategoryDetail(
            UUID userId,
            UUID categoryId,
            String rawMonth
    ) {
        YearMonth targetMonth = resolveMonthOrCurrent(rawMonth);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Category category = categoryRepository.findAccessibleById(categoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        List<Expense> expenses = expenseRepository.findDailyExpensesForUserAndCategoryBetween(
                userId,
                categoryId,
                targetMonth.atDay(1),
                targetMonth.atEndOfMonth()
        );

        BigDecimal totalAmount = expenses.stream()
                .map(Expense::getBaseAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<MonthlyCategoryDetailResponse.CategoryExpenseItem> items = expenses.stream()
                .map(reportMapper::toCategoryExpenseItem)
                .toList();

        return new MonthlyCategoryDetailResponse(
                targetMonth.toString(),
                category.getId(),
                category.getName(),
                user.getBaseCurrency(),
                MoneyUtils.toDisplayScale(totalAmount),
                items
        );
    }

    @Transactional(readOnly = true)
    public MonthlyTrendsResponse getMonthlyTrends(UUID userId, int months, String rawEndMonth) {
        if (months < MIN_TREND_MONTHS || months > MAX_TREND_MONTHS) {
            throw new BadRequestException("months must be between " + MIN_TREND_MONTHS + " and " + MAX_TREND_MONTHS);
        }

        YearMonth endMonth = resolveMonthOrCurrent(rawEndMonth);
        YearMonth startMonth = endMonth.minusMonths(months - 1L);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<YearMonth> window = new ArrayList<>(months);
        List<String> keys = new ArrayList<>(months);
        for (int i = 0; i < months; i++) {
            YearMonth ym = startMonth.plusMonths(i);
            window.add(ym);
            keys.add(ym.toString());
        }

        Map<String, MonthlyRevenue> revenueByMonth = new HashMap<>();
        for (MonthlyRevenue override : monthlyRevenueRepository.findByUserIdAndYearMonthIn(userId, keys)) {
            revenueByMonth.put(override.getYearMonth(), override);
        }

        LocalDate rangeStart = startMonth.atDay(1);
        LocalDate rangeEnd = endMonth.atEndOfMonth();
        List<Expense> dailyExpenses = expenseRepository.findDailyExpensesForUserBetween(userId, rangeStart, rangeEnd);
        List<Income> rangeIncomes = incomeRepository.findByUserIdAndIncomeDateBetweenOrderByIncomeDateDescCreatedAtDesc(
                userId, rangeStart, rangeEnd
        );

        Map<String, BigDecimal> spendingByMonth = new HashMap<>();
        for (Expense expense : dailyExpenses) {
            String key = YearMonth.from(expense.getExpenseDate()).toString();
            spendingByMonth.merge(key, expense.getBaseAmount(), BigDecimal::add);
        }

        Map<String, BigDecimal> extraIncomeByMonth = new HashMap<>();
        for (Income income : rangeIncomes) {
            String key = YearMonth.from(income.getIncomeDate()).toString();
            extraIncomeByMonth.merge(key, income.getBaseAmount(), BigDecimal::add);
        }

        List<MonthlyTrendsResponse.MonthlyTrendPoint> points = new ArrayList<>(months);
        for (YearMonth ym : window) {
            String key = ym.toString();
            MonthlyRevenue override = revenueByMonth.get(key);
            boolean isDefault = override == null;
            BigDecimal baseRev = override != null ? override.getAmount() : user.getDefaultMonthlyRevenue();
            BigDecimal extraRev = extraIncomeByMonth.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal revenue = MoneyUtils.toDisplayScale(baseRev.add(extraRev));
            BigDecimal spending = MoneyUtils.toDisplayScale(spendingByMonth.getOrDefault(key, BigDecimal.ZERO));
            BigDecimal saved = revenue.subtract(spending);
            BigDecimal rate = MoneyUtils.percentage(saved, revenue);

            points.add(new MonthlyTrendsResponse.MonthlyTrendPoint(
                    key,
                    revenue,
                    isDefault,
                    spending,
                    saved,
                    rate
            ));
        }

        return new MonthlyTrendsResponse(user.getBaseCurrency(), points);
    }

    private YearMonth resolveMonthOrCurrent(String rawMonth) {
        if (rawMonth == null || rawMonth.isBlank()) {
            return YearMonth.now(clock);
        }
        return YearMonthUtils.parseOrThrow(rawMonth);
    }

    private static final class CategoryAggregate {
        private final Category category;
        private BigDecimal total = BigDecimal.ZERO;
        private long count = 0;

        private CategoryAggregate(Category category) {
            this.category = category;
        }

        private void add(BigDecimal amount) {
            this.total = this.total.add(amount);
            this.count++;
        }
    }
}
