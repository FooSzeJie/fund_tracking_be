package com.Jayden.personal_finance_tracking_be.paymentmethod.mapper;

import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import org.springframework.stereotype.Component;

@Component
public class PaymentMethodMapper {

    public PaymentMethodResponse toResponse(PaymentMethod paymentMethod) {
        return new PaymentMethodResponse(
                paymentMethod.getId(),
                paymentMethod.getName(),
                paymentMethod.getIcon(),
                paymentMethod.isSystem(),
                paymentMethod.isArchived()
        );
    }
}
