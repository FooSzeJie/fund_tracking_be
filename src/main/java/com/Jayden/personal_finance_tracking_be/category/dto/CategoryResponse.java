package com.Jayden.personal_finance_tracking_be.category.dto;

import java.util.UUID;

public record CategoryResponse(
        UUID id,
        String name,
        String icon,
        String color,
        boolean isSystem,
        boolean isArchived
) {
}
