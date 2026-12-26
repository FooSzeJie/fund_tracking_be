package com.Jayden.personal_finance_tracking_be.group.dto;

import jakarta.validation.constraints.NotNull;

public record SettleSplitRequest(
        @NotNull(message = "settled is required")
        Boolean settled
) {
}
