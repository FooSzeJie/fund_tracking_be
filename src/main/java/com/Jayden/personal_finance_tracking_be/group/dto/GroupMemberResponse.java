package com.Jayden.personal_finance_tracking_be.group.dto;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupRole;
import java.time.Instant;
import java.util.UUID;

public record GroupMemberResponse(
        UUID userId,
        String displayName,
        String email,
        GroupRole role,
        Instant joinedAt
) {
}
