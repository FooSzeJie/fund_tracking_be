package com.Jayden.personal_finance_tracking_be.paymentmethod.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePaymentMethodRequest(
        @NotBlank(message = "name is required")
        @Size(max = 80, message = "name must not exceed 80 characters")
        String name,

        @Size(max = 50, message = "icon must not exceed 50 characters")
        String icon
) {
    public CreatePaymentMethodRequest {
        name = name == null ? null : name.trim();
        icon = icon == null ? null : (icon.trim().isEmpty() ? null : icon.trim());
    }
}
