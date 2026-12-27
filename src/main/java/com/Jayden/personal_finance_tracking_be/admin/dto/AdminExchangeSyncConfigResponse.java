package com.Jayden.personal_finance_tracking_be.admin.dto;

import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeSyncScheduleMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;

public record AdminExchangeSyncConfigResponse(
        boolean enabled,
        ExchangeSyncScheduleMode scheduleMode,
        String dailyTime,
        int intervalHours,
        String timezone,
        String sourceUrl,
        Instant lastSyncedAt,
        String lastSyncStatus,
        String lastSyncMessage,
        Instant updatedAt
) {
    public record UpdateRequest(
            @NotNull(message = "enabled is required")
            Boolean enabled,

            @NotNull(message = "scheduleMode is required")
            ExchangeSyncScheduleMode scheduleMode,

            @NotBlank(message = "dailyTime is required")
            @Pattern(
                    regexp = "^([01]\\d|2[0-3]):[0-5]\\d$",
                    message = "dailyTime must be in 24-hour HH:mm format (e.g. 08:00)"
            )
            String dailyTime,

            @NotNull(message = "intervalHours is required")
            @Min(value = 1, message = "intervalHours must be at least 1")
            @Max(value = 168, message = "intervalHours must be at most 168")
            Integer intervalHours,

            @NotBlank(message = "timezone is required")
            String timezone
    ) {}
}
