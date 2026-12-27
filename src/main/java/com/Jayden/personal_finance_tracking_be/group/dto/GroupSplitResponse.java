package com.Jayden.personal_finance_tracking_be.group.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record GroupSplitResponse(
        UUID id,
        UUID expenseId,
        UUID userId,
        String displayName,
        BigDecimal shareAmount,
        boolean isSettled,
        Instant settledAt
) {
}
