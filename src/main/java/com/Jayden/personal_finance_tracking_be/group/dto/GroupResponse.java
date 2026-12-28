package com.Jayden.personal_finance_tracking_be.group.dto;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record GroupResponse(
        UUID id,
        String name,
        String description,
        GroupMode mode,
        String inviteCode,
        String currency,
        String homeCurrency,
        BigDecimal budgetAmount,
        BigDecimal totalSpent,
        BigDecimal remainingAmount,
        LocalDate startDate,
        LocalDate endDate,
        boolean isArchived,
        UUID ownerId,
        GroupRole role,
        long memberCount,
        Instant createdAt,
        Instant updatedAt
) {
}
