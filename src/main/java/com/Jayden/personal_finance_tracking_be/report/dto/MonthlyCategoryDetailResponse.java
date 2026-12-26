package com.Jayden.personal_finance_tracking_be.report.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MonthlyCategoryDetailResponse(
        String month,
        UUID categoryId,
        String categoryName,
        String currency,
        BigDecimal totalAmount,
        List<CategoryExpenseItem> expenses
) {
    public record CategoryExpenseItem(
            UUID id,
            LocalDate expenseDate,
            BigDecimal amount,
            String currency,
            BigDecimal baseAmount,
            String paymentMethodName,
            String title,
            String note
    ) {
    }
}
