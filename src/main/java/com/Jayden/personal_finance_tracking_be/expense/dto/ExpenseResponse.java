package com.Jayden.personal_finance_tracking_be.expense.dto;

import com.Jayden.personal_finance_tracking_be.expense.entity.ExpenseSplitMode;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSplitResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ExpenseResponse(
        UUID id,
        UsageMode usageMode,
        UUID groupId,
        UUID paidByUserId,
        String paidByDisplayName,
        CategoryRef category,
        PaymentMethodRef paymentMethod,
        BigDecimal amount,
        String currency,
        BigDecimal exchangeRate,
        String baseCurrency,
        BigDecimal baseAmount,
        String groupCurrency,
        BigDecimal groupAmount,
        LocalDate expenseDate,
        String title,
        String note,
        ExpenseSplitMode splitMode,
        List<GroupSplitResponse> splits,
        Instant createdAt,
        Instant updatedAt
) {
    public record CategoryRef(UUID id, String name, String icon, String color) {
    }

    public record PaymentMethodRef(UUID id, String name, String icon) {
    }
}
