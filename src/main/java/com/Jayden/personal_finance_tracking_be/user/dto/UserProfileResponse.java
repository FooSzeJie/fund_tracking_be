package com.Jayden.personal_finance_tracking_be.user.dto;

import com.Jayden.personal_finance_tracking_be.user.entity.SpendingWarningMode;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import java.math.BigDecimal;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String email,
        String displayName,
        String baseCurrency,
        BigDecimal defaultMonthlyRevenue,
        ThemeMode themeMode,
        String language,
        SpendingWarningMode spendingWarningMode,
        BigDecimal spendingWarningValue
) {
}
