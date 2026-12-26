package com.Jayden.personal_finance_tracking_be.report.mapper;

import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.report.dto.MonthlyCategoryDetailResponse;
import org.springframework.stereotype.Component;

@Component
public class ReportMapper {

    public MonthlyCategoryDetailResponse.CategoryExpenseItem toCategoryExpenseItem(Expense expense) {
        return new MonthlyCategoryDetailResponse.CategoryExpenseItem(
                expense.getId(),
                expense.getExpenseDate(),
                MoneyUtils.toDisplayScale(expense.getAmount()),
                expense.getCurrency(),
                MoneyUtils.toDisplayScale(expense.getBaseAmount()),
                expense.getPaymentMethod().getName(),
                expense.getTitle(),
                expense.getNote()
        );
    }
}
