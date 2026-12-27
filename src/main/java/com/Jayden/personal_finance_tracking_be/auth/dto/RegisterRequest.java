package com.Jayden.personal_finance_tracking_be.auth.dto;

import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record RegisterRequest(
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 255, message = "email must not exceed 255 characters")
        String email,

        @NotBlank(message = "password is required")
        @Size(min = 6, max = 100, message = "password must be between 6 and 100 characters")
        String password,

        @NotBlank(message = "displayName is required")
        @Size(max = 100, message = "displayName must not exceed 100 characters")
        String displayName,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "baseCurrency must be a 3-letter ISO-4217 code")
        String baseCurrency,

        @DecimalMin(value = "0.00", message = "defaultMonthlyRevenue must be greater than or equal to 0")
        @Digits(integer = 15, fraction = 4, message = "defaultMonthlyRevenue has invalid precision")
        BigDecimal defaultMonthlyRevenue,

        ThemeMode themeMode,

        @Pattern(regexp = "^(en|zh)$", message = "language must be 'en' or 'zh'")
        String language
) {
    public RegisterRequest {
        email = email == null ? null : email.trim();
        displayName = displayName == null ? null : displayName.trim();
        baseCurrency = baseCurrency == null ? null : baseCurrency.trim();
        language = language == null ? null : language.trim();
    }
}
