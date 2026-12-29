package com.Jayden.personal_finance_tracking_be.bootstrap.dto;

import com.Jayden.personal_finance_tracking_be.category.dto.CategoryResponse;
import com.Jayden.personal_finance_tracking_be.exchange.dto.ExchangeRatesResponse;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.FixedExpenseResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSettlementResponse;
import com.Jayden.personal_finance_tracking_be.income.dto.IncomeResponse;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import com.Jayden.personal_finance_tracking_be.revenue.dto.MonthlyRevenueResponse;
import com.Jayden.personal_finance_tracking_be.user.dto.UserProfileResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Combined initial mobile hydration payload returned by {@code GET /api/v1/bootstrap}
 * to replace 10+ sequential/parallel HTTP calls on launch and pull-to-refresh.
 */
public record BootstrapResponse(
        UserProfileResponse profile,
        List<CategoryResponse> categories,
        List<PaymentMethodResponse> paymentMethods,
        List<GroupResponse> groups,
        List<ExpenseResponse> dailyExpenses,
        List<ExpenseResponse> groupExpenses,
        Map<UUID, GroupSettlementResponse> groupSettlements,
        MonthlyRevenueResponse monthlyRevenue,
        List<FixedExpenseResponse> fixedExpenses,
        List<IncomeResponse> incomes,
        ExchangeRatesResponse exchangeRates
) {
}
