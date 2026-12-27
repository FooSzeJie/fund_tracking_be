package com.Jayden.personal_finance_tracking_be.admin.dto;

import com.Jayden.personal_finance_tracking_be.user.entity.User;
import java.util.UUID;

public record AdminProfileResponse(
        UUID id,
        String email,
        String displayName,
        String role
) {
    public static AdminProfileResponse from(User user) {
        return new AdminProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole().name()
        );
    }
}
