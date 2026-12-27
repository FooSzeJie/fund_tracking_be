package com.Jayden.personal_finance_tracking_be.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth.password-reset")
public record PasswordResetProperties(
        int expirationMinutes,
        int maxAttempts
) {
    public PasswordResetProperties {
        if (expirationMinutes <= 0) {
            expirationMinutes = 15;
        }
        if (maxAttempts <= 0) {
            maxAttempts = 5;
        }
    }
}
