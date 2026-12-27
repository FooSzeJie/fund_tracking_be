package com.Jayden.personal_finance_tracking_be.admin.dto;

import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminUpdateUserRequest(
        @Size(min = 1, max = 100, message = "displayName must be between 1 and 100 characters")
        String displayName,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "homeCurrency must be a 3-letter ISO-4217 code")
        String homeCurrency,

        @Pattern(regexp = "^(en|zh)$", message = "language must be 'en' or 'zh'")
        String language,

        ThemeMode themeMode,

        @Pattern(regexp = "^(ACTIVE|INACTIVE)$", message = "status must be ACTIVE or INACTIVE")
        String status
) {}
