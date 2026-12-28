package com.Jayden.personal_finance_tracking_be.group.dto;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateGroupRequest(
        @Size(min = 1, max = 120, message = "name must be between 1 and 120 characters")
        String name,

        @Size(max = 500, message = "description must not exceed 500 characters")
        String description,

        GroupMode mode,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "homeCurrency must be a 3-letter ISO-4217 code")
        String homeCurrency,

        @DecimalMin(value = "0.00", message = "budgetAmount must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "budgetAmount has invalid precision")
        BigDecimal budgetAmount,

        LocalDate startDate,

        LocalDate endDate,

        Boolean isArchived
) {
    public UpdateGroupRequest {
        description = description == null ? null : (description.trim().isEmpty() ? null : description.trim());
        currency = currency == null ? null : currency.trim();
        homeCurrency = homeCurrency == null ? null : (homeCurrency.trim().isEmpty() ? null : homeCurrency.trim());
    }
}
