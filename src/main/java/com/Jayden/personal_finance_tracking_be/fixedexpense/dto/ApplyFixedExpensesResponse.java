package com.Jayden.personal_finance_tracking_be.fixedexpense.dto;

import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import java.util.List;

public record ApplyFixedExpensesResponse(
        String yearMonth,
        int appliedCount,
        List<ExpenseResponse> createdExpenses
) {
}
