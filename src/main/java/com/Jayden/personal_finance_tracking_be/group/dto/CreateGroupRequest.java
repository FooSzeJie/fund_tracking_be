package com.Jayden.personal_finance_tracking_be.group.dto;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateGroupRequest(
        @NotBlank(message = "name is required")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Size(max = 500, message = "description must not exceed 500 characters")
        String description,

        @NotNull(message = "mode is required")
        GroupMode mode,

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "homeCurrency must be a 3-letter ISO-4217 code")
        String homeCurrency,

        @DecimalMin(value = "0.00", message = "budgetAmount must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "budgetAmount has invalid precision")
        BigDecimal budgetAmount,

        LocalDate startDate,

        LocalDate endDate
) {
    public CreateGroupRequest {
        name = name == null ? null : name.trim();
        description = description == null ? null : (description.trim().isEmpty() ? null : description.trim());
        currency = currency == null ? null : currency.trim();
        homeCurrency = homeCurrency == null ? null : (homeCurrency.trim().isEmpty() ? null : homeCurrency.trim());
        budgetAmount = budgetAmount == null ? BigDecimal.ZERO : budgetAmount;
    }
}
