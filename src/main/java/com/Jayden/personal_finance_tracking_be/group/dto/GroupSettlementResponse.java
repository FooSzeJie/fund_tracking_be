package com.Jayden.personal_finance_tracking_be.group.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GroupSettlementResponse(
        UUID groupId,
        String currency,
        BigDecimal totalGroupSpending,
        BigDecimal sharedSpending,
        BigDecimal selfPaySpending,
        List<MemberBalance> memberBalances,
        List<SettlementTransfer> transfers
) {
    public record MemberBalance(
            UUID userId,
            String displayName,
            BigDecimal totalPaid,
            BigDecimal totalShare,
            BigDecimal netBalance
    ) {
    }

    public record SettlementTransfer(
            UUID fromUserId,
            String fromDisplayName,
            UUID toUserId,
            String toDisplayName,
            BigDecimal amount
    ) {
    }
}
