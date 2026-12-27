package com.Jayden.personal_finance_tracking_be.report.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record MonthlySummaryResponse(
        String month,
        String currency,
        BigDecimal monthlyRevenue,
        boolean isDefaultRevenue,
        BigDecimal totalSpending,
        BigDecimal totalSaved,
        BigDecimal savingsRate,
        List<CategoryBreakdownItem> spendingByCategory
) {
    public record CategoryBreakdownItem(
            UUID categoryId,
            String categoryName,
            String icon,
            String color,
            BigDecimal totalAmount,
            long expenseCount,
            BigDecimal percentage
    ) {
    }
}
