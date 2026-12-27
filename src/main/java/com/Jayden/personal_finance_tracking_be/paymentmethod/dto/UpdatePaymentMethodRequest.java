package com.Jayden.personal_finance_tracking_be.paymentmethod.dto;

import jakarta.validation.constraints.Size;

public record UpdatePaymentMethodRequest(
        @Size(min = 1, max = 80, message = "name must be between 1 and 80 characters")
        String name,

        @Size(max = 50, message = "icon must not exceed 50 characters")
        String icon,

        Boolean isArchived
) {
    public UpdatePaymentMethodRequest {
        icon = icon == null ? null : (icon.trim().isEmpty() ? null : icon.trim());
    }
}
