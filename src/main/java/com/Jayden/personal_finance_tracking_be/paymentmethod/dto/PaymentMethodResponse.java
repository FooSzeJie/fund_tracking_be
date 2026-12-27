package com.Jayden.personal_finance_tracking_be.paymentmethod.dto;

import java.util.UUID;

public record PaymentMethodResponse(
        UUID id,
        String name,
        String icon,
        boolean isSystem,
        boolean isArchived
) {
}
