package com.Jayden.personal_finance_tracking_be.revenue.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UpsertMonthlyRevenueRequest(
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.00", message = "amount must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "amount has invalid precision")
        BigDecimal amount,

        @Size(max = 255, message = "note must not exceed 255 characters")
        String note
) {
    public UpsertMonthlyRevenueRequest {
        note = note == null ? null : (note.trim().isEmpty() ? null : note.trim());
    }
}
