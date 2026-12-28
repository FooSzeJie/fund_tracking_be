package com.Jayden.personal_finance_tracking_be.user.mapper;

import com.Jayden.personal_finance_tracking_be.user.dto.UserProfileResponse;
import com.Jayden.personal_finance_tracking_be.user.entity.SpendingWarningMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserProfileResponse toProfileResponse(User user) {
        BigDecimal revenue = user.getDefaultMonthlyRevenue() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : user.getDefaultMonthlyRevenue().setScale(2, RoundingMode.HALF_UP);

        SpendingWarningMode warningMode = user.getSpendingWarningMode() == null
                ? SpendingWarningMode.NONE
                : user.getSpendingWarningMode();
        BigDecimal warningValue = user.getSpendingWarningValue() == null
                ? null
                : user.getSpendingWarningValue().setScale(2, RoundingMode.HALF_UP);

        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getBaseCurrency(),
                revenue,
                user.getThemeMode(),
                user.getLanguage(),
                warningMode,
                warningValue
        );
    }
}
