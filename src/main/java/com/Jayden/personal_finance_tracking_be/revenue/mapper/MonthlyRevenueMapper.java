package com.Jayden.personal_finance_tracking_be.revenue.mapper;

import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.revenue.dto.MonthlyRevenueResponse;
import com.Jayden.personal_finance_tracking_be.revenue.entity.MonthlyRevenue;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import org.springframework.stereotype.Component;

@Component
public class MonthlyRevenueMapper {

    public MonthlyRevenueResponse toResponse(MonthlyRevenue override) {
        return new MonthlyRevenueResponse(
                override.getYearMonth(),
                MoneyUtils.toDisplayScale(override.getAmount()),
                override.getCurrency(),
                false,
                override.getNote()
        );
    }

    public MonthlyRevenueResponse toDefaultResponse(String yearMonth, User user) {
        return new MonthlyRevenueResponse(
                yearMonth,
                MoneyUtils.toDisplayScale(user.getDefaultMonthlyRevenue()),
                user.getBaseCurrency(),
                true,
                null
        );
    }
}
