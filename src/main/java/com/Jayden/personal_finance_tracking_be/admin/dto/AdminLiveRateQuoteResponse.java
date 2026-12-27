package com.Jayden.personal_finance_tracking_be.admin.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AdminLiveRateQuoteResponse(
        String fromCurrency,
        String toCurrency,
        BigDecimal rate,
        Instant fetchedAt,
        String sourceUrl
) {}
