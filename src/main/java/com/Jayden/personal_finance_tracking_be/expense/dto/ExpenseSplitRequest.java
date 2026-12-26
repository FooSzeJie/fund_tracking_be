package com.Jayden.personal_finance_tracking_be.expense.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record ExpenseSplitRequest(
        @NotNull(message = "userId is required")
        UUID userId,

        @NotNull(message = "shareAmount is required")
        @DecimalMin(value = "0.00", message = "shareAmount must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "shareAmount has invalid precision")
        BigDecimal shareAmount
) {
}
