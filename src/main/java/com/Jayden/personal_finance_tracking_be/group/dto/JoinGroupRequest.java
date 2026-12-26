package com.Jayden.personal_finance_tracking_be.group.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JoinGroupRequest(
        @NotBlank(message = "inviteCode is required")
        @Size(max = 16, message = "inviteCode must not exceed 16 characters")
        String inviteCode
) {
    public JoinGroupRequest {
        inviteCode = inviteCode == null ? null : inviteCode.trim();
    }
}
