package com.Jayden.personal_finance_tracking_be.fixedexpense.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FixedExpenseResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String categoryIcon,
        String categoryColor,
        UUID paymentMethodId,
        String paymentMethodName,
        String paymentMethodIcon,
        String title,
        BigDecimal amount,
        String currency,
        int dayOfMonth,
        boolean active,
        String note,
        Instant createdAt,
        Instant updatedAt
) {
}
