package com.Jayden.personal_finance_tracking_be.exchange.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record ExchangeRatesResponse(
        String base,
        Map<String, BigDecimal> rates,
        Instant updatedAt
) {
}
