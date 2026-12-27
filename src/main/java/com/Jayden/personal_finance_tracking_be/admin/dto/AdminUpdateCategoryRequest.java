package com.Jayden.personal_finance_tracking_be.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminUpdateCategoryRequest(
        @NotBlank(message = "name is required")
        @Size(max = 80, message = "name must not exceed 80 characters")
        String name,

        @Size(max = 20, message = "color must not exceed 20 characters")
        String color
) {}
