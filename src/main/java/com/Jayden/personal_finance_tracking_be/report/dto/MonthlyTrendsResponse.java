package com.Jayden.personal_finance_tracking_be.report.dto;

import java.math.BigDecimal;
import java.util.List;

public record MonthlyTrendsResponse(
        String currency,
        List<MonthlyTrendPoint> points
) {
    public record MonthlyTrendPoint(
            String month,
            BigDecimal monthlyRevenue,
            boolean isDefaultRevenue,
            BigDecimal totalSpending,
            BigDecimal totalSaved,
            BigDecimal savingsRate
    ) {
    }
}
