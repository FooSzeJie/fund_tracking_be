package com.Jayden.personal_finance_tracking_be.admin.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminExchangeRateResponse(
        UUID id,
        String fromCurrency,
        String toCurrency,
        BigDecimal rate,
        Instant updatedAt
) {
    public record UpsertRequest(
            @NotBlank(message = "fromCurrency is required")
            @Pattern(regexp = "^[A-Za-z]{3}$", message = "fromCurrency must be a 3-letter ISO-4217 code")
            String fromCurrency,

            @Pattern(regexp = "^[A-Za-z]{3}$", message = "toCurrency must be a 3-letter ISO-4217 code")
            String toCurrency,

            @NotNull(message = "rate is required")
            @DecimalMin(value = "0.000001", message = "rate must be positive")
            @Digits(integer = 11, fraction = 8, message = "rate has invalid precision")
            BigDecimal rate
    ) {}
}
