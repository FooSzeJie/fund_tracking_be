package com.Jayden.personal_finance_tracking_be.auth.service;

public interface PasswordResetEmailSender {

    void sendPasswordResetCode(
            String toEmail,
            String displayName,
            String verificationCode,
            int expiresInMinutes,
            String language
    );
}
