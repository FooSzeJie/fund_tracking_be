package com.Jayden.personal_finance_tracking_be.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.api-key")
public record ApiKeyProperties(
        String headerName,
        String mobileKey,
        String dashboardKey
) {
    public static final String DEFAULT_HEADER_NAME = "X-API-Key";

    public ApiKeyProperties {
        if (headerName == null || headerName.isBlank()) {
            headerName = DEFAULT_HEADER_NAME;
        } else {
            headerName = headerName.trim();
        }
        mobileKey = mobileKey == null ? "" : mobileKey.trim();
        dashboardKey = dashboardKey == null ? "" : dashboardKey.trim();
    }
}
