package com.Jayden.personal_finance_tracking_be.category.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateCategoryRequest(
        @Size(min = 1, max = 80, message = "name must be between 1 and 80 characters")
        String name,

        @Size(max = 50, message = "icon must not exceed 50 characters")
        String icon,

        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "color must be a 6-digit hex code (e.g. #10B981)")
        String color,

        Boolean isArchived
) {
    public UpdateCategoryRequest {
        icon = icon == null ? null : (icon.trim().isEmpty() ? null : icon.trim());
        color = color == null ? null : (color.trim().isEmpty() ? null : color.trim().toUpperCase());
    }
}
