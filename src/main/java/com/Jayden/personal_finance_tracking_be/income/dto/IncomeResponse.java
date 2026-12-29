package com.Jayden.personal_finance_tracking_be.income.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record IncomeResponse(
        UUID id,
        String title,
        String source,
        BigDecimal amount,
        String currency,
        BigDecimal exchangeRate,
        String baseCurrency,
        BigDecimal baseAmount,
        LocalDate incomeDate,
        String note,
        Instant createdAt,
        Instant updatedAt
) {
}
