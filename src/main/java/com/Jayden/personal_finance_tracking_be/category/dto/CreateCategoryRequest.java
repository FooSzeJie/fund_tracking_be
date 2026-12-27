package com.Jayden.personal_finance_tracking_be.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
        @NotBlank(message = "name is required")
        @Size(max = 80, message = "name must not exceed 80 characters")
        String name,

        @Size(max = 50, message = "icon must not exceed 50 characters")
        String icon,

        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "color must be a 6-digit hex code (e.g. #10B981)")
        String color
) {
    public CreateCategoryRequest {
        name = name == null ? null : name.trim();
        icon = icon == null ? null : (icon.trim().isEmpty() ? null : icon.trim());
        color = color == null ? null : (color.trim().isEmpty() ? null : color.trim().toUpperCase());
    }
}
