package com.Jayden.personal_finance_tracking_be.auth.dto;

import com.Jayden.personal_finance_tracking_be.user.dto.UserProfileResponse;

public record AuthResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        String refreshToken,
        UserProfileResponse user
) {
    public static AuthResponse bearer(
            String accessToken,
            long expiresIn,
            String refreshToken,
            UserProfileResponse user
    ) {
        return new AuthResponse("Bearer", accessToken, expiresIn, refreshToken, user);
    }
}
