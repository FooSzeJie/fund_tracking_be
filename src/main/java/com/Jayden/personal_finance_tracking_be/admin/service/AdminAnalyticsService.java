package com.Jayden.personal_finance_tracking_be.admin.service;

import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.CategoryMetric;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.CohortPreferenceBreakdown;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.CurrencyShare;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.CustomPaymentCluster;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.FxCorridorMetric;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.Kpis;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.LanguageShare;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.MonthlyTrajectoryPoint;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.PaymentTagMetric;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.PlatformUserRecord;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.RevenueModes;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.ThemeShare;
import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeRate;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeRateRepository;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.entity.FinanceGroup;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMember;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.entity.MonthlyRevenue;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminAnalyticsService {

    private static final String BASE_REPORTING_CURRENCY = "MYR";
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int TRAJECTORY_MONTHS = 6;
    private static final String[] CUSTOM_CLUSTER_COLORS = {
            "#8B5CF6", "#06B6D4", "#EC4899", "#F59E0B", "#10B981", "#6366F1"
    };

    private static final Map<String, String> SYSTEM_CATEGORY_KEYS = Map.of(
            "food & beverage", "cat_fnb",
            "bills", "cat_bills",
            "transport", "cat_transport",
            "item", "cat_item",
            "game", "cat_game",
            "network fee", "cat_network",
            "other", "cat_other"
    );

    private static final Map<String, String> SYSTEM_PAYMENT_KEYS = Map.of(
            "tng", "pm_tng",
            "debit card", "pm_debit",
            "credit card", "pm_credit",
            "cash", "pm_cash",
            "other", "pm_other"
    );

    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final CategoryRepository categoryRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final FinanceGroupRepository financeGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final MonthlyRevenueRepository monthlyRevenueRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PlatformAnalyticsSnapshotResponse getOverview(String requestedMonth) {
        YearMonth currentMonth = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        YearMonth selectedMonth = parseYearMonthOrDefault(requestedMonth, currentMonth);
        YearMonth prevMonth = selectedMonth.minusMonths(1);

        List<User> platformUsers = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.USER)
                .toList();
        Set<UUID> platformUserIds = platformUsers.stream().map(User::getId).collect(Collectors.toSet());

        List<Expense> allExpenses = expenseRepository.findAllWithDetails().stream()
                .filter(e -> platformUserIds.contains(e.getUser().getId()))
                .toList();
        List<Category> allCategories = categoryRepository.findAllWithUser();
        List<PaymentMethod> allPaymentMethods = paymentMethodRepository.findAllWithUser();
        List<FinanceGroup> allGroups = financeGroupRepository.findAll().stream()
                .filter(g -> !g.isArchived())
                .toList();
        List<GroupMember> allMemberships = groupMemberRepository.findAllWithGroupAndUser().stream()
                .filter(gm -> !gm.getGroup().isArchived() && platformUserIds.contains(gm.getUser().getId()))
                .toList();
        List<MonthlyRevenue> allRevenues = monthlyRevenueRepository.findAllWithUser().stream()
                .filter(mr -> platformUserIds.contains(mr.getUser().getId()))
                .toList();
        List<ExchangeRate> allExchangeRates = exchangeRateRepository.findAll();

        Map<String, BigDecimal> toMyrRates = buildToMyrRates(allExchangeRates);

        // Build available months window (at least 6 trailing months through max activity/current month)
        YearMonth latestMonth = currentMonth;
        if (selectedMonth.isAfter(latestMonth)) {
            latestMonth = selectedMonth;
        }
        YearMonth earliestMonth = latestMonth.minusMonths(TRAJECTORY_MONTHS - 1);
        for (Expense e : allExpenses) {
            YearMonth ym = YearMonth.from(e.getExpenseDate());
            if (ym.isBefore(earliestMonth)) {
                earliestMonth = ym;
            }
            if (ym.isAfter(latestMonth)) {
                latestMonth = ym;
            }
        }
        for (User u : platformUsers) {
            YearMonth ym = YearMonth.from(u.getCreatedAt().atOffset(ZoneOffset.UTC));
            if (ym.isBefore(earliestMonth)) {
                earliestMonth = ym;
            }
        }
        // Keep availableMonths clean (cap at trailing 24 months max)
        YearMonth minAllowed = latestMonth.minusMonths(23);
        if (earliestMonth.isBefore(minAllowed)) {
            earliestMonth = minAllowed;
        }
        List<String> availableMonths = new ArrayList<>();
        for (YearMonth ym = earliestMonth; !ym.isAfter(latestMonth); ym = ym.plusMonths(1)) {
            availableMonths.add(ym.toString());
        }

        // Build 6-month trajectory ending at selectedMonth
        List<MonthlyTrajectoryPoint> trajectory = new ArrayList<>();
        for (int i = TRAJECTORY_MONTHS - 1; i >= 0; i--) {
            YearMonth ym = selectedMonth.minusMonths(i);
            trajectory.add(computeTrajectoryPoint(
                    ym, platformUsers, allExpenses, allGroups, allRevenues, toMyrRates
            ));
        }

        MonthlyTrajectoryPoint currentPoint = trajectory.get(trajectory.size() - 1);
        MonthlyTrajectoryPoint prevPoint = trajectory.size() >= 2
                ? trajectory.get(trajectory.size() - 2)
                : computeTrajectoryPoint(prevMonth, platformUsers, allExpenses, allGroups, allRevenues, toMyrRates);

        // Split selected & previous month expenses cleanly by UsageMode (STRICT separation)
        List<Expense> selectedDaily = filterByMonthAndMode(allExpenses, selectedMonth, UsageMode.DAILY);
        List<Expense> prevDaily = filterByMonthAndMode(allExpenses, prevMonth, UsageMode.DAILY);
        List<Expense> selectedGroup = filterByMonthAndMode(allExpenses, selectedMonth, UsageMode.GROUP);
        List<Expense> prevGroup = filterByMonthAndMode(allExpenses, prevMonth, UsageMode.GROUP);

        // Custom monthly revenue override share among platform users in selectedMonth
        String selectedMonthKey = selectedMonth.toString();
        long usersWithOverride = allRevenues.stream()
                .filter(mr -> selectedMonthKey.equals(mr.getYearMonth()))
                .map(mr -> mr.getUser().getId())
                .distinct()
                .count();
        int customRevenuePct = platformUsers.isEmpty()
                ? 0
                : (int) Math.round((usersWithOverride * 100.0) / platformUsers.size());

        // Group utilization & shared group stats
        GroupHealthMetrics groupHealth = computeGroupHealth(allGroups, allMemberships, allExpenses, selectedMonth);

        Kpis kpis = new Kpis(
                currentPoint.mau(),
                pctDelta(BigDecimal.valueOf(currentPoint.mau()), BigDecimal.valueOf(prevPoint.mau())),
                currentPoint.wau(),
                currentPoint.newUsers(),
                currentPoint.d30Retention(),
                currentPoint.dailyVolumeMyr(),
                pctDelta(currentPoint.dailyVolumeMyr(), prevPoint.dailyVolumeMyr()),
                currentPoint.dailyEntries(),
                currentPoint.medianSavingsRate(),
                currentPoint.medianSavingsRate().subtract(prevPoint.medianSavingsRate()).setScale(1, RoundingMode.HALF_UP),
                customRevenuePct,
                currentPoint.travelVolumeMyr(),
                pctDelta(currentPoint.travelVolumeMyr(), prevPoint.travelVolumeMyr()),
                currentPoint.activeGroups(),
                currentPoint.sharedGroups(),
                currentPoint.personalGroups(),
                groupHealth.sharedGroupPct(),
                groupHealth.avgSharedMembers(),
                groupHealth.avgBudgetUtilizationPct(),
                groupHealth.overBudgetTripPct()
        );

        List<CategoryMetric> categories = computeCategoryMetrics(
                allCategories, selectedDaily, prevDaily, toMyrRates
        );
        List<CategoryMetric> customCategoryClusters = computeCustomCategoryClusters(
                selectedDaily, prevDaily, toMyrRates
        );
        List<FxCorridorMetric> fxCorridors = computeFxCorridors(
                selectedGroup, prevGroup, allExchangeRates, toMyrRates
        );
        List<PaymentTagMetric> paymentTags = computePaymentTagMetrics(
                allPaymentMethods, selectedDaily, prevDaily, selectedGroup, prevGroup, toMyrRates
        );
        List<CustomPaymentCluster> customPaymentClusters = computeCustomPaymentClusters(
                allPaymentMethods, selectedDaily, selectedGroup
        );
        CohortPreferenceBreakdown preferences = computePreferences(platformUsers, customRevenuePct);
        List<PlatformUserRecord> userRecords = buildUserDirectory(platformUsers, allExpenses, allMemberships);

        return new PlatformAnalyticsSnapshotResponse(
                selectedMonth.toString(),
                availableMonths,
                false,
                kpis,
                trajectory,
                categories,
                customCategoryClusters,
                fxCorridors,
                paymentTags,
                customPaymentClusters,
                preferences,
                userRecords
        );
    }

    private MonthlyTrajectoryPoint computeTrajectoryPoint(
            YearMonth ym,
            List<User> platformUsers,
            List<Expense> allExpenses,
            List<FinanceGroup> allGroups,
            List<MonthlyRevenue> allRevenues,
            Map<String, BigDecimal> toMyrRates
    ) {
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();
        Instant monthStartInst = monthStart.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthEndInst = monthEnd.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        LocalDate wauStart = monthEnd.minusDays(6);

        List<Expense> monthExpenses = allExpenses.stream()
                .filter(e -> !e.getExpenseDate().isBefore(monthStart) && !e.getExpenseDate().isAfter(monthEnd))
                .toList();

        Set<UUID> mauUsers = new HashSet<>();
        Set<UUID> wauUsers = new HashSet<>();
        int newUsers = 0;

        for (User u : platformUsers) {
            if (!u.getCreatedAt().isBefore(monthStartInst) && u.getCreatedAt().isBefore(monthEndInst)) {
                newUsers++;
                mauUsers.add(u.getId());
                LocalDate createdDate = u.getCreatedAt().atOffset(ZoneOffset.UTC).toLocalDate();
                if (!createdDate.isBefore(wauStart) && !createdDate.isAfter(monthEnd)) {
                    wauUsers.add(u.getId());
                }
            }
        }
        for (Expense e : monthExpenses) {
            mauUsers.add(e.getUser().getId());
            if (!e.getExpenseDate().isBefore(wauStart)) {
                wauUsers.add(e.getUser().getId());
            }
        }

        BigDecimal d7 = computeRetentionPct(platformUsers, allExpenses, monthEnd, 7);
        BigDecimal d30 = computeRetentionPct(platformUsers, allExpenses, monthEnd, 30);
        BigDecimal d90 = computeRetentionPct(platformUsers, allExpenses, monthEnd, 90);

        BigDecimal dailyVol = BigDecimal.ZERO;
        int dailyEntries = 0;
        BigDecimal travelVol = BigDecimal.ZERO;
        int travelEntries = 0;
        Map<UUID, BigDecimal> dailySpentByUserMyr = new HashMap<>();

        for (Expense e : monthExpenses) {
            BigDecimal myr = toMyr(e, toMyrRates);
            if (e.getUsageMode() == UsageMode.DAILY) {
                dailyVol = dailyVol.add(myr);
                dailyEntries++;
                dailySpentByUserMyr.merge(e.getUser().getId(), myr, BigDecimal::add);
            } else {
                travelVol = travelVol.add(myr);
                travelEntries++;
            }
        }

        // Median savings rate across users with positive monthly revenue (DAILY spending only!)
        String ymKey = ym.toString();
        Map<UUID, MonthlyRevenue> overrideByUser = allRevenues.stream()
                .filter(mr -> ymKey.equals(mr.getYearMonth()))
                .collect(Collectors.toMap(mr -> mr.getUser().getId(), mr -> mr, (a, b) -> a));

        List<BigDecimal> savingsRates = new ArrayList<>();
        for (User u : platformUsers) {
            if (!u.getCreatedAt().isBefore(monthEndInst)) {
                continue;
            }
            MonthlyRevenue override = overrideByUser.get(u.getId());
            BigDecimal revMyr = override != null
                    ? convertToMyr(override.getAmount(), override.getCurrency(), toMyrRates)
                    : convertToMyr(u.getDefaultMonthlyRevenue(), u.getBaseCurrency(), toMyrRates);
            if (revMyr.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal spent = dailySpentByUserMyr.getOrDefault(u.getId(), BigDecimal.ZERO);
                BigDecimal rate = revMyr.subtract(spent)
                        .multiply(HUNDRED)
                        .divide(revMyr, 1, RoundingMode.HALF_UP);
                if (rate.compareTo(BigDecimal.ZERO) < 0) {
                    rate = BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
                }
                savingsRates.add(rate);
            }
        }
        BigDecimal medianSavingsRate = median(savingsRates);

        int activeGroups = 0;
        int sharedGroups = 0;
        int personalGroups = 0;
        for (FinanceGroup g : allGroups) {
            if (g.getCreatedAt().isBefore(monthEndInst)) {
                activeGroups++;
                if (g.getMode() == GroupMode.SHARED) {
                    sharedGroups++;
                } else {
                    personalGroups++;
                }
            }
        }

        boolean isHolidayOnset = ym.getMonthValue() == 11 || ym.getMonthValue() == 12;

        return new MonthlyTrajectoryPoint(
                ym.toString(),
                mauUsers.size(),
                wauUsers.size(),
                newUsers,
                d7,
                d30,
                d90,
                dailyVol.setScale(2, RoundingMode.HALF_UP),
                dailyEntries,
                medianSavingsRate,
                travelVol.setScale(2, RoundingMode.HALF_UP),
                travelEntries,
                activeGroups,
                sharedGroups,
                personalGroups,
                isHolidayOnset
        );
    }

    private BigDecimal computeRetentionPct(
            List<User> platformUsers,
            List<Expense> allExpenses,
            LocalDate windowEnd,
            int days
    ) {
        LocalDate windowStart = windowEnd.minusDays(days - 1L);
        Instant cohortCutoff = windowStart.atStartOfDay().toInstant(ZoneOffset.UTC);

        Set<UUID> cohort = platformUsers.stream()
                .filter(u -> u.getCreatedAt().isBefore(cohortCutoff))
                .map(User::getId)
                .collect(Collectors.toSet());
        if (cohort.isEmpty()) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }

        Set<UUID> retained = allExpenses.stream()
                .filter(e -> cohort.contains(e.getUser().getId()))
                .filter(e -> !e.getExpenseDate().isBefore(windowStart) && !e.getExpenseDate().isAfter(windowEnd))
                .map(e -> e.getUser().getId())
                .collect(Collectors.toSet());

        return BigDecimal.valueOf(retained.size())
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(cohort.size()), 1, RoundingMode.HALF_UP);
    }

    private GroupHealthMetrics computeGroupHealth(
            List<FinanceGroup> allGroups,
            List<GroupMember> allMemberships,
            List<Expense> allExpenses,
            YearMonth selectedMonth
    ) {
        Instant monthEndInst = selectedMonth.atEndOfMonth().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        List<FinanceGroup> active = allGroups.stream()
                .filter(g -> g.getCreatedAt().isBefore(monthEndInst))
                .toList();
        if (active.isEmpty()) {
            return new GroupHealthMetrics(0, BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP), 0, BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
        }

        Map<UUID, Long> membersByGroup = allMemberships.stream()
                .collect(Collectors.groupingBy(gm -> gm.getGroup().getId(), Collectors.counting()));
        Map<UUID, BigDecimal> spentByGroup = new HashMap<>();
        for (Expense e : allExpenses) {
            if (e.getUsageMode() == UsageMode.GROUP && e.getGroup() != null) {
                BigDecimal groupAmt = e.getGroupAmount() != null ? e.getGroupAmount() : e.getAmount();
                spentByGroup.merge(e.getGroup().getId(), groupAmt, BigDecimal::add);
            }
        }

        long sharedCount = 0;
        long totalSharedMembers = 0;
        BigDecimal totalUtilization = BigDecimal.ZERO;
        int budgetedGroups = 0;
        int overBudgetCount = 0;

        for (FinanceGroup g : active) {
            if (g.getMode() == GroupMode.SHARED) {
                sharedCount++;
                totalSharedMembers += membersByGroup.getOrDefault(g.getId(), 1L);
            }
            if (g.getBudgetAmount() != null && g.getBudgetAmount().compareTo(BigDecimal.ZERO) > 0) {
                budgetedGroups++;
                BigDecimal spent = spentByGroup.getOrDefault(g.getId(), BigDecimal.ZERO);
                BigDecimal util = spent.multiply(HUNDRED).divide(g.getBudgetAmount(), 2, RoundingMode.HALF_UP);
                totalUtilization = totalUtilization.add(util);
                if (spent.compareTo(g.getBudgetAmount()) > 0) {
                    overBudgetCount++;
                }
            }
        }

        int sharedGroupPct = (int) Math.round((sharedCount * 100.0) / active.size());
        BigDecimal avgSharedMembers = sharedCount == 0
                ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(totalSharedMembers).divide(BigDecimal.valueOf(sharedCount), 1, RoundingMode.HALF_UP);
        int avgUtilPct = budgetedGroups == 0
                ? 0
                : totalUtilization.divide(BigDecimal.valueOf(budgetedGroups), 0, RoundingMode.HALF_UP).intValue();
        BigDecimal overBudgetPct = budgetedGroups == 0
                ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(overBudgetCount).multiply(HUNDRED).divide(BigDecimal.valueOf(budgetedGroups), 1, RoundingMode.HALF_UP);

        return new GroupHealthMetrics(sharedGroupPct, avgSharedMembers, avgUtilPct, overBudgetPct);
    }

    private List<CategoryMetric> computeCategoryMetrics(
            List<Category> allCategories,
            List<Expense> selectedDaily,
            List<Expense> prevDaily,
            Map<String, BigDecimal> toMyrRates
    ) {
        List<Category> activeSystemCategories = allCategories.stream()
                .filter(c -> c.isSystem() && !c.isArchived())
                .toList();

        BigDecimal totalDailyVol = sumMyr(selectedDaily, toMyrRates);

        Map<UUID, List<Expense>> selectedBySysId = new HashMap<>();
        Map<UUID, BigDecimal> prevVolBySysId = new HashMap<>();
        List<Expense> selectedCustom = new ArrayList<>();
        BigDecimal prevCustomVol = BigDecimal.ZERO;

        for (Expense e : selectedDaily) {
            if (e.getCategory().isSystem()) {
                selectedBySysId.computeIfAbsent(e.getCategory().getId(), k -> new ArrayList<>()).add(e);
            } else {
                selectedCustom.add(e);
            }
        }
        for (Expense e : prevDaily) {
            BigDecimal myr = toMyr(e, toMyrRates);
            if (e.getCategory().isSystem()) {
                prevVolBySysId.merge(e.getCategory().getId(), myr, BigDecimal::add);
            } else {
                prevCustomVol = prevCustomVol.add(myr);
            }
        }

        List<CategoryMetric> metrics = new ArrayList<>();
        for (Category cat : activeSystemCategories) {
            List<Expense> catExpenses = selectedBySysId.getOrDefault(cat.getId(), List.of());
            BigDecimal prevVol = prevVolBySysId.getOrDefault(cat.getId(), BigDecimal.ZERO);
            metrics.add(buildCategoryMetric(
                    cat.getId().toString(),
                    resolveCategoryNameKey(cat),
                    "SYSTEM",
                    cat.getColor() != null && !cat.getColor().isBlank() ? cat.getColor() : "#6B7280",
                    null,
                    catExpenses,
                    prevVol,
                    totalDailyVol,
                    toMyrRates
            ));
        }

        long distinctCustomCategories = allCategories.stream()
                .filter(c -> !c.isSystem() && !c.isArchived())
                .map(c -> c.getName().trim().toLowerCase(Locale.ROOT))
                .distinct()
                .count();

        if (!selectedCustom.isEmpty() || distinctCustomCategories > 0) {
            metrics.add(buildCategoryMetric(
                    "cat_custom",
                    "cat_custom",
                    "CUSTOM_AGGREGATED",
                    "#8B5CF6",
                    (int) distinctCustomCategories,
                    selectedCustom,
                    prevCustomVol,
                    totalDailyVol,
                    toMyrRates
            ));
        }

        metrics.sort(Comparator.comparing(CategoryMetric::volumeMyr).reversed()
                .thenComparing(CategoryMetric::nameKey));
        return metrics;
    }

    private List<CategoryMetric> computeCustomCategoryClusters(
            List<Expense> selectedDaily,
            List<Expense> prevDaily,
            Map<String, BigDecimal> toMyrRates
    ) {
        BigDecimal totalDailyVol = sumMyr(selectedDaily, toMyrRates);

        Map<String, List<Expense>> selectedByName = new LinkedHashMap<>();
        Map<String, String> displayNameByKey = new HashMap<>();
        Map<String, String> colorByKey = new HashMap<>();
        Map<String, BigDecimal> prevVolByName = new HashMap<>();

        for (Expense e : selectedDaily) {
            if (!e.getCategory().isSystem()) {
                String key = e.getCategory().getName().trim().toLowerCase(Locale.ROOT);
                selectedByName.computeIfAbsent(key, k -> new ArrayList<>()).add(e);
                displayNameByKey.putIfAbsent(key, e.getCategory().getName().trim());
                if (e.getCategory().getColor() != null && !e.getCategory().getColor().isBlank()) {
                    colorByKey.putIfAbsent(key, e.getCategory().getColor());
                }
            }
        }
        for (Expense e : prevDaily) {
            if (!e.getCategory().isSystem()) {
                String key = e.getCategory().getName().trim().toLowerCase(Locale.ROOT);
                prevVolByName.merge(key, toMyr(e, toMyrRates), BigDecimal::add);
            }
        }

        List<CategoryMetric> clusters = new ArrayList<>();
        int idx = 0;
        for (Map.Entry<String, List<Expense>> entry : selectedByName.entrySet()) {
            String key = entry.getKey();
            List<Expense> exps = entry.getValue();
            int distinctUsers = (int) exps.stream().map(e -> e.getUser().getId()).distinct().count();
            String color = colorByKey.getOrDefault(key, CUSTOM_CLUSTER_COLORS[idx % CUSTOM_CLUSTER_COLORS.length]);
            clusters.add(buildCategoryMetric(
                    "cust_" + Math.abs(key.hashCode()),
                    displayNameByKey.get(key),
                    "CUSTOM_AGGREGATED",
                    color,
                    distinctUsers,
                    exps,
                    prevVolByName.getOrDefault(key, BigDecimal.ZERO),
                    totalDailyVol,
                    toMyrRates
            ));
            idx++;
        }

        clusters.sort(Comparator.comparing(CategoryMetric::volumeMyr).reversed());
        return clusters;
    }

    private CategoryMetric buildCategoryMetric(
            String id,
            String nameKey,
            String origin,
            String color,
            Integer customTagCount,
            List<Expense> expenses,
            BigDecimal prevVolume,
            BigDecimal totalDailyVol,
            Map<String, BigDecimal> toMyrRates
    ) {
        int entries = expenses.size();
        BigDecimal volume = sumMyr(expenses, toMyrRates).setScale(2, RoundingMode.HALF_UP);
        BigDecimal sharePct = sharePct(volume, totalDailyVol);
        BigDecimal momDelta = pctDelta(volume, prevVolume);
        BigDecimal avgTicket = entries == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : volume.divide(BigDecimal.valueOf(entries), 2, RoundingMode.HALF_UP);

        Map<String, Long> pmCounts = expenses.stream()
                .collect(Collectors.groupingBy(e -> resolvePaymentNameKey(e.getPaymentMethod()), Collectors.counting()));
        List<Map.Entry<String, Long>> sortedPm = pmCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .toList();

        String topPmKey = sortedPm.isEmpty() ? "pm_other" : sortedPm.get(0).getKey();
        int topPmShare = sortedPm.isEmpty() || entries == 0
                ? 0
                : (int) Math.round((sortedPm.get(0).getValue() * 100.0) / entries);
        String secondPmKey = sortedPm.size() >= 2 ? sortedPm.get(1).getKey() : "pm_other";
        int secondPmShare = sortedPm.size() >= 2 && entries > 0
                ? (int) Math.round((sortedPm.get(1).getValue() * 100.0) / entries)
                : 0;

        long zhCount = expenses.stream()
                .filter(e -> "zh".equalsIgnoreCase(e.getUser().getLanguage()))
                .count();
        int zhShare = entries == 0 ? 0 : (int) Math.round((zhCount * 100.0) / entries);
        int enShare = entries == 0 ? 0 : 100 - zhShare;

        return new CategoryMetric(
                id,
                nameKey,
                origin,
                color,
                customTagCount,
                entries,
                volume,
                sharePct,
                momDelta,
                avgTicket,
                topPmKey,
                topPmShare,
                secondPmKey,
                secondPmShare,
                enShare,
                zhShare
        );
    }

    private List<FxCorridorMetric> computeFxCorridors(
            List<Expense> selectedGroup,
            List<Expense> prevGroup,
            List<ExchangeRate> referenceRates,
            Map<String, BigDecimal> toMyrRates
    ) {
        BigDecimal totalTravelVol = sumMyr(selectedGroup, toMyrRates);

        Map<String, List<Expense>> selectedByPair = new LinkedHashMap<>();
        Map<String, BigDecimal> prevVolByPair = new HashMap<>();

        for (Expense e : selectedGroup) {
            String from = e.getCurrency().trim().toUpperCase(Locale.ROOT);
            String to = e.getUser().getBaseCurrency().trim().toUpperCase(Locale.ROOT);
            if (!from.equals(to)) {
                String pair = from + "->" + to;
                selectedByPair.computeIfAbsent(pair, k -> new ArrayList<>()).add(e);
            }
        }
        for (Expense e : prevGroup) {
            String from = e.getCurrency().trim().toUpperCase(Locale.ROOT);
            String to = e.getUser().getBaseCurrency().trim().toUpperCase(Locale.ROOT);
            if (!from.equals(to)) {
                String pair = from + "->" + to;
                prevVolByPair.merge(pair, toMyr(e, toMyrRates), BigDecimal::add);
            }
        }

        List<FxCorridorMetric> corridors = new ArrayList<>();
        Set<String> seenPairs = new HashSet<>();

        for (Map.Entry<String, List<Expense>> entry : selectedByPair.entrySet()) {
            String pairKey = entry.getKey();
            seenPairs.add(pairKey);
            String[] parts = pairKey.split("->");
            List<Expense> exps = entry.getValue();

            int activeGroups = (int) exps.stream()
                    .map(Expense::getGroup)
                    .filter(Objects::nonNull)
                    .map(FinanceGroup::getId)
                    .distinct()
                    .count();
            long sharedExps = exps.stream()
                    .filter(e -> e.getGroup() != null && e.getGroup().getMode() == GroupMode.SHARED)
                    .count();
            int sharedRatio = exps.isEmpty() ? 0 : (int) Math.round((sharedExps * 100.0) / exps.size());

            BigDecimal rateSum = exps.stream()
                    .map(Expense::getExchangeRate)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal avgRate = rateSum.divide(BigDecimal.valueOf(exps.size()), 4, RoundingMode.HALF_UP);

            BigDecimal vol = sumMyr(exps, toMyrRates).setScale(2, RoundingMode.HALF_UP);
            BigDecimal prevVol = prevVolByPair.getOrDefault(pairKey, BigDecimal.ZERO);

            String topPm = exps.stream()
                    .collect(Collectors.groupingBy(e -> resolvePaymentNameKey(e.getPaymentMethod()), Collectors.counting()))
                    .entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse("pm_credit");

            corridors.add(new FxCorridorMetric(
                    "fx_" + parts[0].toLowerCase(Locale.ROOT) + "_" + parts[1].toLowerCase(Locale.ROOT),
                    parts[0],
                    parts[1],
                    activeGroups,
                    exps.size(),
                    avgRate,
                    vol,
                    sharePct(vol, totalTravelVol),
                    pctDelta(vol, prevVol),
                    sharedRatio,
                    topPm
            ));
        }

        // Also surface configured reference exchange_rates pairs to MYR (with 0 entries if no trips yet)
        for (ExchangeRate ref : referenceRates) {
            String from = ref.getFromCurrency().trim().toUpperCase(Locale.ROOT);
            String to = ref.getToCurrency().trim().toUpperCase(Locale.ROOT);
            String pairKey = from + "->" + to;
            if (!seenPairs.contains(pairKey)) {
                corridors.add(new FxCorridorMetric(
                        ref.getId().toString(),
                        from,
                        to,
                        0,
                        0,
                        ref.getRate().setScale(4, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP),
                        0,
                        "pm_credit"
                ));
            }
        }

        corridors.sort(Comparator.comparing(FxCorridorMetric::volumeMyr).reversed()
                .thenComparing(FxCorridorMetric::fromCurrency));
        return corridors;
    }

    private List<PaymentTagMetric> computePaymentTagMetrics(
            List<PaymentMethod> allPaymentMethods,
            List<Expense> selectedDaily,
            List<Expense> prevDaily,
            List<Expense> selectedGroup,
            List<Expense> prevGroup,
            Map<String, BigDecimal> toMyrRates
    ) {
        List<PaymentMethod> activeSystemPms = allPaymentMethods.stream()
                .filter(pm -> pm.isSystem() && !pm.isArchived())
                .toList();

        BigDecimal totalDailyVol = sumMyr(selectedDaily, toMyrRates);
        BigDecimal totalTravelVol = sumMyr(selectedGroup, toMyrRates);

        Map<UUID, List<Expense>> dailyBySys = new HashMap<>();
        Map<UUID, List<Expense>> travelBySys = new HashMap<>();
        Map<UUID, BigDecimal> prevTotalBySys = new HashMap<>();
        List<Expense> customDaily = new ArrayList<>();
        List<Expense> customTravel = new ArrayList<>();
        BigDecimal prevCustomTotal = BigDecimal.ZERO;

        for (Expense e : selectedDaily) {
            if (e.getPaymentMethod().isSystem()) {
                dailyBySys.computeIfAbsent(e.getPaymentMethod().getId(), k -> new ArrayList<>()).add(e);
            } else {
                customDaily.add(e);
            }
        }
        for (Expense e : selectedGroup) {
            if (e.getPaymentMethod().isSystem()) {
                travelBySys.computeIfAbsent(e.getPaymentMethod().getId(), k -> new ArrayList<>()).add(e);
            } else {
                customTravel.add(e);
            }
        }
        for (Expense e : prevDaily) {
            BigDecimal myr = toMyr(e, toMyrRates);
            if (e.getPaymentMethod().isSystem()) {
                prevTotalBySys.merge(e.getPaymentMethod().getId(), myr, BigDecimal::add);
            } else {
                prevCustomTotal = prevCustomTotal.add(myr);
            }
        }
        for (Expense e : prevGroup) {
            BigDecimal myr = toMyr(e, toMyrRates);
            if (e.getPaymentMethod().isSystem()) {
                prevTotalBySys.merge(e.getPaymentMethod().getId(), myr, BigDecimal::add);
            } else {
                prevCustomTotal = prevCustomTotal.add(myr);
            }
        }

        List<PaymentTagMetric> tags = new ArrayList<>();
        for (PaymentMethod pm : activeSystemPms) {
            List<Expense> dExps = dailyBySys.getOrDefault(pm.getId(), List.of());
            List<Expense> tExps = travelBySys.getOrDefault(pm.getId(), List.of());
            BigDecimal dVol = sumMyr(dExps, toMyrRates).setScale(2, RoundingMode.HALF_UP);
            BigDecimal tVol = sumMyr(tExps, toMyrRates).setScale(2, RoundingMode.HALF_UP);
            BigDecimal prevCombined = prevTotalBySys.getOrDefault(pm.getId(), BigDecimal.ZERO);

            tags.add(new PaymentTagMetric(
                    pm.getId().toString(),
                    resolvePaymentNameKey(pm),
                    "SYSTEM",
                    sharePct(dVol, totalDailyVol),
                    sharePct(tVol, totalTravelVol),
                    dExps.size(),
                    tExps.size(),
                    dVol,
                    tVol,
                    pctDelta(dVol.add(tVol), prevCombined),
                    null
            ));
        }

        long distinctCustomCount = allPaymentMethods.stream()
                .filter(pm -> !pm.isSystem() && !pm.isArchived())
                .map(pm -> pm.getName().trim().toLowerCase(Locale.ROOT))
                .distinct()
                .count();

        if (!customDaily.isEmpty() || !customTravel.isEmpty() || distinctCustomCount > 0) {
            BigDecimal dVol = sumMyr(customDaily, toMyrRates).setScale(2, RoundingMode.HALF_UP);
            BigDecimal tVol = sumMyr(customTravel, toMyrRates).setScale(2, RoundingMode.HALF_UP);
            tags.add(new PaymentTagMetric(
                    "pm_custom",
                    "pm_custom",
                    "CUSTOM_AGGREGATED",
                    sharePct(dVol, totalDailyVol),
                    sharePct(tVol, totalTravelVol),
                    customDaily.size(),
                    customTravel.size(),
                    dVol,
                    tVol,
                    pctDelta(dVol.add(tVol), prevCustomTotal),
                    (int) distinctCustomCount
            ));
        }

        tags.sort(Comparator.comparing(PaymentTagMetric::dailyVolumeMyr).reversed()
                .thenComparing(PaymentTagMetric::travelVolumeMyr).reversed()
                .thenComparing(PaymentTagMetric::nameKey));
        return tags;
    }

    private List<CustomPaymentCluster> computeCustomPaymentClusters(
            List<PaymentMethod> allPaymentMethods,
            List<Expense> selectedDaily,
            List<Expense> selectedGroup
    ) {
        Map<String, String> displayByKey = new HashMap<>();
        Map<String, Set<UUID>> usersByKey = new HashMap<>();
        Map<String, Integer> entriesByKey = new HashMap<>();

        for (PaymentMethod pm : allPaymentMethods) {
            if (!pm.isSystem() && !pm.isArchived()) {
                String key = pm.getName().trim().toLowerCase(Locale.ROOT);
                displayByKey.putIfAbsent(key, pm.getName().trim());
                if (pm.getUser() != null) {
                    usersByKey.computeIfAbsent(key, k -> new HashSet<>()).add(pm.getUser().getId());
                }
            }
        }

        int totalCustomEntries = 0;
        List<Expense> combined = new ArrayList<>(selectedDaily.size() + selectedGroup.size());
        combined.addAll(selectedDaily);
        combined.addAll(selectedGroup);
        for (Expense e : combined) {
            if (!e.getPaymentMethod().isSystem()) {
                String key = e.getPaymentMethod().getName().trim().toLowerCase(Locale.ROOT);
                displayByKey.putIfAbsent(key, e.getPaymentMethod().getName().trim());
                usersByKey.computeIfAbsent(key, k -> new HashSet<>()).add(e.getUser().getId());
                entriesByKey.merge(key, 1, Integer::sum);
                totalCustomEntries++;
            }
        }

        final int denominator = totalCustomEntries;
        return displayByKey.entrySet().stream()
                .map(entry -> {
                    String key = entry.getKey();
                    int tagged = entriesByKey.getOrDefault(key, 0);
                    int usersCount = usersByKey.getOrDefault(key, Set.of()).size();
                    BigDecimal share = denominator == 0
                            ? sharePct(BigDecimal.valueOf(usersCount), BigDecimal.valueOf(Math.max(1, usersByKey.values().stream().mapToInt(Set::size).sum())))
                            : sharePct(BigDecimal.valueOf(tagged), BigDecimal.valueOf(denominator));
                    return new CustomPaymentCluster(entry.getValue(), usersCount, tagged, share);
                })
                .sorted(Comparator.comparingInt(CustomPaymentCluster::taggedEntries).reversed()
                        .thenComparingInt(CustomPaymentCluster::usersCount).reversed())
                .limit(6)
                .toList();
    }

    private CohortPreferenceBreakdown computePreferences(List<User> platformUsers, int customRevenuePct) {
        int total = platformUsers.size();
        if (total == 0) {
            return new CohortPreferenceBreakdown(
                    List.of(),
                    List.of(
                            new LanguageShare("en", "English (EN)", BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)),
                            new LanguageShare("zh", "中文 (ZH)", BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP))
                    ),
                    List.of(
                            new ThemeShare("LIGHT", BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)),
                            new ThemeShare("DARK", BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)),
                            new ThemeShare("SYSTEM", BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP))
                    ),
                    new RevenueModes(100, 0)
            );
        }

        BigDecimal totalBd = BigDecimal.valueOf(total);

        Map<String, Long> currCounts = platformUsers.stream()
                .collect(Collectors.groupingBy(u -> u.getBaseCurrency().trim().toUpperCase(Locale.ROOT), Collectors.counting()));
        List<CurrencyShare> currencies = currCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new CurrencyShare(
                        e.getKey(),
                        sharePct(BigDecimal.valueOf(e.getValue()), totalBd),
                        e.getValue().intValue()
                ))
                .toList();

        long enCount = platformUsers.stream().filter(u -> !"zh".equalsIgnoreCase(u.getLanguage())).count();
        long zhCount = total - enCount;
        List<LanguageShare> languages = List.of(
                new LanguageShare("en", "English (EN)", sharePct(BigDecimal.valueOf(enCount), totalBd)),
                new LanguageShare("zh", "中文 (ZH)", sharePct(BigDecimal.valueOf(zhCount), totalBd))
        );

        long lightCount = platformUsers.stream().filter(u -> u.getThemeMode() == ThemeMode.LIGHT).count();
        long darkCount = platformUsers.stream().filter(u -> u.getThemeMode() == ThemeMode.DARK).count();
        long sysCount = total - lightCount - darkCount;
        List<ThemeShare> themes = List.of(
                new ThemeShare("LIGHT", sharePct(BigDecimal.valueOf(lightCount), totalBd)),
                new ThemeShare("DARK", sharePct(BigDecimal.valueOf(darkCount), totalBd)),
                new ThemeShare("SYSTEM", sharePct(BigDecimal.valueOf(sysCount), totalBd))
        );

        int clampedCustom = Math.max(0, Math.min(100, customRevenuePct));
        return new CohortPreferenceBreakdown(
                currencies,
                languages,
                themes,
                new RevenueModes(100 - clampedCustom, clampedCustom)
        );
    }

    private List<PlatformUserRecord> buildUserDirectory(
            List<User> platformUsers,
            List<Expense> allExpenses,
            List<GroupMember> allMemberships
    ) {
        LocalDate cutoff30d = LocalDate.now(clock.withZone(ZoneOffset.UTC)).minusDays(30);
        Map<UUID, Integer> dailyCount30d = new HashMap<>();
        Map<UUID, Instant> lastActiveByUser = new HashMap<>();

        for (Expense e : allExpenses) {
            UUID uid = e.getUser().getId();
            if (e.getUsageMode() == UsageMode.DAILY && !e.getExpenseDate().isBefore(cutoff30d)) {
                dailyCount30d.merge(uid, 1, Integer::sum);
            }
            Instant ts = e.getCreatedAt();
            lastActiveByUser.merge(uid, ts, (a, b) -> a.isAfter(b) ? a : b);
        }

        Map<UUID, Long> groupsByUser = allMemberships.stream()
                .collect(Collectors.groupingBy(gm -> gm.getUser().getId(), Collectors.counting()));

        return platformUsers.stream()
                .sorted(Comparator.comparing(User::getCreatedAt).reversed())
                .map(u -> {
                    Instant lastTs = lastActiveByUser.getOrDefault(u.getId(), u.getUpdatedAt());
                    if (lastTs == null || u.getCreatedAt().isAfter(lastTs)) {
                        lastTs = u.getCreatedAt();
                    }
                    String lang = "zh".equalsIgnoreCase(u.getLanguage()) ? "zh" : "en";
                    return new PlatformUserRecord(
                            u.getId().toString(),
                            u.getDisplayName(),
                            maskEmail(u.getEmail()),
                            u.getBaseCurrency().trim().toUpperCase(Locale.ROOT),
                            lang,
                            u.getThemeMode().name(),
                            dailyCount30d.getOrDefault(u.getId(), 0),
                            groupsByUser.getOrDefault(u.getId(), 0L).intValue(),
                            u.isActive() ? "ACTIVE" : "INACTIVE",
                            u.getCreatedAt().atOffset(ZoneOffset.UTC).toLocalDate().toString(),
                            lastTs.atOffset(ZoneOffset.UTC).toLocalDate().toString()
                    );
                })
                .toList();
    }

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        String local = email.substring(0, at);
        String domain = email.substring(at);
        if (local.length() <= 2) {
            return local.charAt(0) + "***" + domain;
        }
        return local.substring(0, 2) + "***" + domain;
    }

    private List<Expense> filterByMonthAndMode(List<Expense> expenses, YearMonth ym, UsageMode mode) {
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();
        return expenses.stream()
                .filter(e -> e.getUsageMode() == mode)
                .filter(e -> !e.getExpenseDate().isBefore(start) && !e.getExpenseDate().isAfter(end))
                .toList();
    }

    private Map<String, BigDecimal> buildToMyrRates(List<ExchangeRate> rates) {
        Map<String, BigDecimal> map = new HashMap<>();
        map.put(BASE_REPORTING_CURRENCY, BigDecimal.ONE);
        for (ExchangeRate er : rates) {
            String from = er.getFromCurrency().trim().toUpperCase(Locale.ROOT);
            String to = er.getToCurrency().trim().toUpperCase(Locale.ROOT);
            if (BASE_REPORTING_CURRENCY.equals(to)) {
                map.put(from, er.getRate());
            } else if (BASE_REPORTING_CURRENCY.equals(from) && er.getRate().compareTo(BigDecimal.ZERO) > 0) {
                map.putIfAbsent(to, BigDecimal.ONE.divide(er.getRate(), 8, RoundingMode.HALF_UP));
            }
        }
        return map;
    }

    private BigDecimal toMyr(Expense e, Map<String, BigDecimal> toMyrRates) {
        return convertToMyr(e.getBaseAmount(), e.getUser().getBaseCurrency(), toMyrRates);
    }

    private BigDecimal convertToMyr(BigDecimal amount, String currency, Map<String, BigDecimal> toMyrRates) {
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        String code = currency == null ? BASE_REPORTING_CURRENCY : currency.trim().toUpperCase(Locale.ROOT);
        if (BASE_REPORTING_CURRENCY.equals(code)) {
            return amount;
        }
        BigDecimal rate = toMyrRates.getOrDefault(code, BigDecimal.ONE);
        return amount.multiply(rate).setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal sumMyr(List<Expense> expenses, Map<String, BigDecimal> toMyrRates) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Expense e : expenses) {
            sum = sum.add(toMyr(e, toMyrRates));
        }
        return sum;
    }

    private BigDecimal sharePct(BigDecimal part, BigDecimal total) {
        if (total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return part.multiply(HUNDRED).divide(total, 1, RoundingMode.HALF_UP);
    }

    private BigDecimal pctDelta(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) <= 0) {
            return current != null && current.compareTo(BigDecimal.ZERO) > 0
                    ? HUNDRED.setScale(1, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return current.subtract(previous)
                .multiply(HUNDRED)
                .divide(previous, 1, RoundingMode.HALF_UP);
    }

    private BigDecimal median(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        List<BigDecimal> sorted = values.stream().sorted().toList();
        int n = sorted.size();
        if (n % 2 == 1) {
            return sorted.get(n / 2).setScale(1, RoundingMode.HALF_UP);
        }
        return sorted.get(n / 2 - 1)
                .add(sorted.get(n / 2))
                .divide(new BigDecimal("2"), 1, RoundingMode.HALF_UP);
    }

    private String resolveCategoryNameKey(Category category) {
        if (category.isSystem()) {
            String mapped = SYSTEM_CATEGORY_KEYS.get(category.getName().trim().toLowerCase(Locale.ROOT));
            if (mapped != null) {
                return mapped;
            }
        }
        return category.getName().trim();
    }

    private String resolvePaymentNameKey(PaymentMethod paymentMethod) {
        if (paymentMethod.isSystem()) {
            String mapped = SYSTEM_PAYMENT_KEYS.get(paymentMethod.getName().trim().toLowerCase(Locale.ROOT));
            if (mapped != null) {
                return mapped;
            }
        }
        return paymentMethod.getName().trim();
    }

    private YearMonth parseYearMonthOrDefault(String raw, YearMonth fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return YearMonth.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("month must follow YYYY-MM format");
        }
    }

    private record GroupHealthMetrics(
            int sharedGroupPct,
            BigDecimal avgSharedMembers,
            int avgBudgetUtilizationPct,
            BigDecimal overBudgetTripPct
    ) {}
}
