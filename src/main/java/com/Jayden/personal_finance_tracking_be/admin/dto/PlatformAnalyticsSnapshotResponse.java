package com.Jayden.personal_finance_tracking_be.admin.dto;

import java.math.BigDecimal;
import java.util.List;

public record PlatformAnalyticsSnapshotResponse(
        String month,
        List<String> availableMonths,
        boolean isSyntheticPreview,
        Kpis kpis,
        List<MonthlyTrajectoryPoint> trajectory,
        List<CategoryMetric> categories,
        List<CategoryMetric> customCategoryClusters,
        List<FxCorridorMetric> fxCorridors,
        List<PaymentTagMetric> paymentTags,
        List<CustomPaymentCluster> customPaymentClusters,
        CohortPreferenceBreakdown preferences,
        List<PlatformUserRecord> users
) {
    public record Kpis(
            int mau,
            BigDecimal mauMomPct,
            int wau,
            int newSignups,
            BigDecimal d30Retention,
            BigDecimal dailyVolumeMyr,
            BigDecimal dailyVolumeMomPct,
            int dailyEntries,
            BigDecimal medianSavingsRate,
            BigDecimal savingsRateMomPp,
            int customRevenuePct,
            BigDecimal travelVolumeMyr,
            BigDecimal travelVolumeMomPct,
            int activeGroups,
            int sharedGroups,
            int personalGroups,
            int sharedGroupPct,
            BigDecimal avgSharedMembers,
            int avgBudgetUtilizationPct,
            BigDecimal overBudgetTripPct
    ) {}

    public record MonthlyTrajectoryPoint(
            String month,
            int mau,
            int wau,
            int newUsers,
            BigDecimal d7Retention,
            BigDecimal d30Retention,
            BigDecimal d90Retention,
            BigDecimal dailyVolumeMyr,
            int dailyEntries,
            BigDecimal medianSavingsRate,
            BigDecimal travelVolumeMyr,
            int travelEntries,
            int activeGroups,
            int sharedGroups,
            int personalGroups,
            boolean isHolidayOnset
    ) {}

    public record CategoryMetric(
            String id,
            String nameKey,
            String origin,
            String color,
            Integer customTagCount,
            int entries,
            BigDecimal volumeMyr,
            BigDecimal sharePct,
            BigDecimal momDeltaPct,
            BigDecimal avgTicketMyr,
            String topPaymentTagKey,
            int topPaymentSharePct,
            String secondPaymentTagKey,
            int secondPaymentSharePct,
            int enSharePct,
            int zhSharePct
    ) {}

    public record FxCorridorMetric(
            String id,
            String fromCurrency,
            String toCurrency,
            int activeGroups,
            int entries,
            BigDecimal avgLockedRate,
            BigDecimal volumeMyr,
            BigDecimal travelSharePct,
            BigDecimal momDeltaPct,
            int sharedRatioPct,
            String topPaymentTagKey
    ) {}

    public record PaymentTagMetric(
            String id,
            String nameKey,
            String origin,
            BigDecimal dailySharePct,
            BigDecimal travelSharePct,
            int dailyEntries,
            int travelEntries,
            BigDecimal dailyVolumeMyr,
            BigDecimal travelVolumeMyr,
            BigDecimal momDeltaPct,
            Integer customCount
    ) {}

    public record CustomPaymentCluster(
            String name,
            int usersCount,
            int taggedEntries,
            BigDecimal shareOfCustomPct
    ) {}

    public record CurrencyShare(String code, BigDecimal sharePct, int users) {}

    public record LanguageShare(String code, String label, BigDecimal sharePct) {}

    public record ThemeShare(String mode, BigDecimal sharePct) {}

    public record RevenueModes(int defaultPct, int customOverridePct) {}

    public record CohortPreferenceBreakdown(
            List<CurrencyShare> currencies,
            List<LanguageShare> languages,
            List<ThemeShare> themes,
            RevenueModes revenueModes
    ) {}

    public record PlatformUserRecord(
            String id,
            String displayName,
            String maskedEmail,
            String homeCurrency,
            String language,
            String themeMode,
            int dailyEntries30d,
            int activeGroups,
            String status,
            String joinedAt,
            String lastActiveAt
    ) {}
}
