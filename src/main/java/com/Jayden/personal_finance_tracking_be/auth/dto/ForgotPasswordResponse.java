package com.Jayden.personal_finance_tracking_be.auth.dto;

public record ForgotPasswordResponse(
        String message,
        int expiresInMinutes
) {
}
