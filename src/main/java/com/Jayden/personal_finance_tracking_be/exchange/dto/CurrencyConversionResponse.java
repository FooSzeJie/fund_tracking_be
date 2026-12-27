package com.Jayden.personal_finance_tracking_be.exchange.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CurrencyConversionResponse(
        String from,
        String to,
        BigDecimal amount,
        BigDecimal rate,
        BigDecimal convertedAmount,
        Instant updatedAt
) {
}
