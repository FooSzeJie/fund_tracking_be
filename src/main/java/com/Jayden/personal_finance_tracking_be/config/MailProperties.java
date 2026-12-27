package com.Jayden.personal_finance_tracking_be.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(
        String from,
        String host,
        int port,
        String username,
        String password,
        boolean auth,
        boolean starttls,
        boolean logCodeWhenSmtpUnconfigured
) {
    public MailProperties {
        if (from == null || from.isBlank()) {
            from = "no-reply@personalfinancetracking.local";
        } else {
            from = from.trim();
        }
        host = host == null ? "" : host.trim();
        if (port <= 0) {
            port = 587;
        }
        username = username == null ? "" : username.trim();
        password = password == null ? "" : password;
    }

    public boolean isSmtpConfigured() {
        return !host.isBlank();
    }
}
