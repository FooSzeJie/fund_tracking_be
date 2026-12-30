package com.Jayden.personal_finance_tracking_be.expense.dto;

import com.Jayden.personal_finance_tracking_be.expense.entity.ExpenseSplitMode;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateExpenseRequest(
        @NotNull(message = "usageMode is required")
        UsageMode usageMode,

        UUID groupId,

        @NotNull(message = "categoryId is required")
        UUID categoryId,

        @NotNull(message = "paymentMethodId is required")
        UUID paymentMethodId,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.0001", message = "amount must be greater than 0")
        @Digits(integer = 15, fraction = 4, message = "amount has invalid precision")
        BigDecimal amount,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @DecimalMin(value = "0.00000001", message = "exchangeRate must be greater than 0")
        @Digits(integer = 11, fraction = 8, message = "exchangeRate has invalid precision")
        BigDecimal exchangeRate,

        @NotNull(message = "expenseDate is required")
        LocalDate expenseDate,

        @Size(max = 120, message = "title must not exceed 120 characters")
        String title,

        @Size(max = 500, message = "note must not exceed 500 characters")
        String note,

        ExpenseSplitMode splitMode,

        @Valid
        List<ExpenseSplitRequest> splits
) {
    public CreateExpenseRequest {
        currency = currency == null ? null : (currency.trim().isEmpty() ? null : currency.trim());
        title = title == null ? null : (title.trim().isEmpty() ? null : title.trim());
        note = note == null ? null : (note.trim().isEmpty() ? null : note.trim());
    }
}
