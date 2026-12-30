package com.Jayden.personal_finance_tracking_be.group.dto;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GroupSummaryResponse(
        UUID groupId,
        String name,
        GroupMode mode,
        String inviteCode,
        String currency,
        BigDecimal budgetAmount,
        BigDecimal totalSpent,
        BigDecimal sharedSpent,
        BigDecimal selfPaySpent,
        BigDecimal remainingAmount,
        BigDecimal percentUsed,
        boolean isOverBudget,
        String homeCurrency,
        BigDecimal totalSpentHomeCurrency,
        BigDecimal budgetAmountHomeCurrency,
        BigDecimal remainingAmountHomeCurrency,
        List<CategorySpendingItem> spendingByCategory
) {
    public record CategorySpendingItem(
            UUID categoryId,
            String categoryName,
            String icon,
            String color,
            BigDecimal totalAmount,
            BigDecimal totalAmountHomeCurrency,
            long expenseCount,
            BigDecimal percentage
    ) {
    }
}
