package com.Jayden.personal_finance_tracking_be.fixedexpense.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record UpdateFixedExpenseRequest(
        UUID categoryId,

        UUID paymentMethodId,

        @Size(min = 1, max = 160, message = "title must be between 1 and 160 characters")
        String title,

        @DecimalMin(value = "0.01", message = "amount must be greater than 0")
        @Digits(integer = 15, fraction = 4, message = "amount has invalid precision")
        BigDecimal amount,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @Min(value = 1, message = "dayOfMonth must be between 1 and 31")
        @Max(value = 31, message = "dayOfMonth must be between 1 and 31")
        Integer dayOfMonth,

        Boolean active,

        @Size(max = 500, message = "note must not exceed 500 characters")
        String note
) {
    public UpdateFixedExpenseRequest {
        title = title == null ? null : title.trim();
        currency = currency == null ? null : currency.trim();
        note = note == null ? null : (note.trim().isEmpty() ? null : note.trim());
    }
}
