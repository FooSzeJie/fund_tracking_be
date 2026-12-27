package com.Jayden.personal_finance_tracking_be.security;

/**
 * Classifies first-party client applications so Mobile and Superadmin Dashboard
 * API keys and JWT access tokens can never be mixed across route namespaces.
 */
public enum ClientApp {
    MOBILE,
    DASHBOARD;

    /**
     * Resolves which client application is required for the given request path,
     * or {@code null} if the path is outside the versioned API (e.g. Actuator health).
     */
    public static ClientApp requiredForPath(String requestUri) {
        if (requestUri == null || !requestUri.startsWith("/api/")) {
            return null;
        }
        if (requestUri.equals("/api/v1/admin") || requestUri.startsWith("/api/v1/admin/")) {
            return DASHBOARD;
        }
        return MOBILE;
    }
}
