package com.Jayden.personal_finance_tracking_be.admin.dto;

import java.util.List;

public record AdminExchangeSyncResultResponse(
        int updatedCount,
        int skippedCount,
        AdminExchangeSyncConfigResponse config,
        List<AdminExchangeRateResponse> rates
) {}
