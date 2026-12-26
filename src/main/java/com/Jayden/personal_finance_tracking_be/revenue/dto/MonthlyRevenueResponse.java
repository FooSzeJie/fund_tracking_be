package com.Jayden.personal_finance_tracking_be.revenue.dto;

import java.math.BigDecimal;

public record MonthlyRevenueResponse(
        String yearMonth,
        BigDecimal amount,
        String currency,
        boolean isDefault,
        String note
) {
}
