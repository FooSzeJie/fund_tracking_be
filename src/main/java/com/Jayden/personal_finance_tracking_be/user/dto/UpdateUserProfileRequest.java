package com.Jayden.personal_finance_tracking_be.user.dto;

import com.Jayden.personal_finance_tracking_be.user.entity.SpendingWarningMode;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UpdateUserProfileRequest(
        @Size(min = 1, max = 100, message = "displayName must be between 1 and 100 characters")
        String displayName,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "baseCurrency must be a 3-letter ISO-4217 code")
        String baseCurrency,

        @DecimalMin(value = "0.00", message = "defaultMonthlyRevenue must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "defaultMonthlyRevenue has invalid precision")
        BigDecimal defaultMonthlyRevenue,

        ThemeMode themeMode,

        @Pattern(regexp = "^(en|zh)$", message = "language must be 'en' or 'zh'")
        String language,

        SpendingWarningMode spendingWarningMode,

        @DecimalMin(value = "0.00", message = "spendingWarningValue must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "spendingWarningValue has invalid precision")
        BigDecimal spendingWarningValue
) {
}
