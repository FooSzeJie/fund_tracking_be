package com.Jayden.personal_finance_tracking_be.income.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateIncomeRequest(
        @NotBlank(message = "title is required")
        @Size(max = 160, message = "title must not exceed 160 characters")
        String title,

        @Size(max = 60, message = "source must not exceed 60 characters")
        String source,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be greater than 0")
        @Digits(integer = 15, fraction = 4, message = "amount has invalid precision")
        BigDecimal amount,

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @DecimalMin(value = "0.000001", message = "exchangeRate must be greater than 0")
        @Digits(integer = 11, fraction = 8, message = "exchangeRate has invalid precision")
        BigDecimal exchangeRate,

        @NotNull(message = "incomeDate is required")
        LocalDate incomeDate,

        @Size(max = 500, message = "note must not exceed 500 characters")
        String note
) {
    public CreateIncomeRequest {
        title = title == null ? null : title.trim();
        source = source == null ? null : (source.trim().isEmpty() ? null : source.trim());
        currency = currency == null ? null : currency.trim();
        note = note == null ? null : (note.trim().isEmpty() ? null : note.trim());
    }
}
