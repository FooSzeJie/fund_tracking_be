package com.Jayden.personal_finance_tracking_be.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.config.SecurityConfig;
import org.junit.jupiter.api.Test;

class ApiKeyConfigurationValidatorTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void distinctKeysMeetingMinimumLength_passStartupValidation() {
        ApiKeyProperties props = new ApiKeyProperties(
                "X-API-Key",
                "pft_mb_test_key_012345",
                "pft_dash_test_key_012345"
        );

        assertThatCode(() -> securityConfig.apiKeyConfigurationValidator(props).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @Test
    void identicalMobileAndDashboardKeys_failFastOnStartup() {
        ApiKeyProperties props = new ApiKeyProperties(
                "X-API-Key",
                "shared-api-key-1234567890",
                "shared-api-key-1234567890"
        );

        assertThatThrownBy(() -> securityConfig.apiKeyConfigurationValidator(props).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be distinct");
    }

    @Test
    void missingOrTooShortKeys_failFastOnStartup() {
        ApiKeyProperties missingDashboard = new ApiKeyProperties(
                "X-API-Key",
                "pft_mb_test_key_012345",
                ""
        );
        assertThatThrownBy(() -> securityConfig.apiKeyConfigurationValidator(missingDashboard).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("API_KEY_DASHBOARD");

        ApiKeyProperties shortMobile = new ApiKeyProperties(
                "X-API-Key",
                "too-short",
                "pft_dash_test_key_012345"
        );
        assertThatThrownBy(() -> securityConfig.apiKeyConfigurationValidator(shortMobile).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 16 characters");
    }
}
