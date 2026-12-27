package com.Jayden.personal_finance_tracking_be.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.admin.bootstrap")
public record AdminBootstrapProperties(
        Boolean enabled,
        String email,
        String password,
        String displayName,
        Boolean resetPassword
) {
    public AdminBootstrapProperties {
        if (enabled == null) {
            enabled = Boolean.TRUE;
        }
        if (displayName == null || displayName.isBlank()) {
            displayName = "Superadmin";
        }
        if (resetPassword == null) {
            resetPassword = Boolean.FALSE;
        }
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    public boolean shouldResetPassword() {
        return Boolean.TRUE.equals(resetPassword);
    }

    public boolean isConfigured() {
        return isEnabled()
                && email != null && !email.isBlank()
                && !(email.startsWith("${") && email.endsWith("}"))
                && password != null && !password.isBlank()
                && !(password.startsWith("${") && password.endsWith("}"));
    }
}
