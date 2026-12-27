package com.Jayden.personal_finance_tracking_be.admin.dto;

public record AdminAuthResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        String refreshToken,
        AdminProfileResponse admin
) {
    public static AdminAuthResponse bearer(
            String accessToken,
            long expiresIn,
            String refreshToken,
            AdminProfileResponse admin
    ) {
        return new AdminAuthResponse("Bearer", accessToken, expiresIn, refreshToken, admin);
    }
}
