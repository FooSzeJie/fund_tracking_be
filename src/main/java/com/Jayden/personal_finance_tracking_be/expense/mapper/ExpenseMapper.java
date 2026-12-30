package com.Jayden.personal_finance_tracking_be.expense.mapper;

import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.entity.ExpenseSplitMode;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSplitResponse;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupExpenseSplit;
import com.Jayden.personal_finance_tracking_be.group.mapper.GroupMapper;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ExpenseMapper {

    private final GroupMapper groupMapper;

    public ExpenseResponse toResponse(Expense expense, List<GroupExpenseSplit> splits) {
        String groupCurrency = expense.getGroup() != null ? expense.getGroup().getCurrency() : null;
        BigDecimal groupAmount = expense.getGroupAmount() != null
                ? MoneyUtils.toDisplayScale(expense.getGroupAmount())
                : null;

        List<GroupSplitResponse> splitResponses = splits == null
                ? List.of()
                : splits.stream().map(groupMapper::toSplitResponse).toList();

        return new ExpenseResponse(
                expense.getId(),
                expense.getUsageMode(),
                expense.getGroup() != null ? expense.getGroup().getId() : null,
                expense.getUser().getId(),
                expense.getUser().getDisplayName(),
                new ExpenseResponse.CategoryRef(
                        expense.getCategory().getId(),
                        expense.getCategory().getName(),
                        expense.getCategory().getIcon(),
                        expense.getCategory().getColor()
                ),
                new ExpenseResponse.PaymentMethodRef(
                        expense.getPaymentMethod().getId(),
                        expense.getPaymentMethod().getName(),
                        expense.getPaymentMethod().getIcon()
                ),
                MoneyUtils.toDisplayScale(expense.getAmount()),
                expense.getCurrency(),
                MoneyUtils.toRateScale(expense.getExchangeRate()),
                expense.getUser().getBaseCurrency(),
                MoneyUtils.toDisplayScale(expense.getBaseAmount()),
                groupCurrency,
                groupAmount,
                expense.getExpenseDate(),
                expense.getTitle(),
                expense.getNote(),
                expense.getSplitMode() != null ? expense.getSplitMode() : ExpenseSplitMode.SHARED,
                splitResponses,
                expense.getCreatedAt(),
                expense.getUpdatedAt()
        );
    }
}
