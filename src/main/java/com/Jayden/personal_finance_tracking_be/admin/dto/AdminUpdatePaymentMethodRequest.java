package com.Jayden.personal_finance_tracking_be.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminUpdatePaymentMethodRequest(
        @NotBlank(message = "name is required")
        @Size(max = 80, message = "name must not exceed 80 characters")
        String name
) {}
