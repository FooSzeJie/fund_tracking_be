package com.Jayden.personal_finance_tracking_be.exchange;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeRate;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeSyncConfig;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeSyncScheduleMode;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeRateRepository;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeSyncConfigRepository;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeRateFeedClient;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeRateSyncService;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ExchangeRateSyncIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ApiKeyProperties apiKeyProperties;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private ExchangeRateRepository exchangeRateRepository;
    @Autowired private ExchangeSyncConfigRepository syncConfigRepository;
    @Autowired private ExchangeRateSyncService exchangeRateSyncService;

    @MockitoBean
    private ExchangeRateFeedClient feedClient;

    private String adminToken;
    private String mobileToken;
    private Map<String, BigDecimal> originalRates;

    @BeforeEach
    void setUp() throws Exception {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        // Clean any AUD test currency left by previous runs and snapshot original rates
        exchangeRateRepository.findByFromCurrencyAndToCurrency("AUD", "MYR")
                .ifPresent(exchangeRateRepository::delete);
        originalRates = new HashMap<>();
        for (ExchangeRate rate : exchangeRateRepository.findAll()) {
            originalRates.put(rate.getFromCurrency().trim() + ":" + rate.getToCurrency().trim(), rate.getRate());
        }
        originalRates = new HashMap<>();
        exchangeRateRepository.findAll().forEach(r ->
                originalRates.put(r.getFromCurrency() + ":" + r.getToCurrency(), r.getRate())
        );

        userRepository.save(User.builder()
                .email("fxadmin@financeadmin.my")
                .passwordHash(passwordEncoder.encode("SuperSecret123!"))
                .displayName("FX Admin")
                .baseCurrency("MYR")
                .defaultMonthlyRevenue(BigDecimal.ZERO)
                .themeMode(ThemeMode.DARK)
                .language("en")
                .role(UserRole.SUPERADMIN)
                .active(true)
                .build());

        userRepository.save(User.builder()
                .email("fxmobile@example.com")
                .passwordHash(passwordEncoder.encode("MobilePass123!"))
                .displayName("Mobile User")
                .baseCurrency("MYR")
                .defaultMonthlyRevenue(new BigDecimal("5000.00"))
                .themeMode(ThemeMode.LIGHT)
                .language("en")
                .role(UserRole.USER)
                .active(true)
                .build());

        adminToken = login("/api/v1/admin/auth/login", apiKeyProperties.dashboardKey(),
                "fxadmin@financeadmin.my", "SuperSecret123!");
        mobileToken = login("/api/v1/auth/login", apiKeyProperties.mobileKey(),
                "fxmobile@example.com", "MobilePass123!");

        // Stub live online feed (1 MYR -> X target)
        when(feedClient.fetchRatesFromBase(anyString())).thenReturn(Map.of(
                "MYR", new BigDecimal("1.0"),
                "USD", new BigDecimal("0.2250"),     // 1 USD -> 4.444444 MYR
                "SGD", new BigDecimal("0.3020"),     // 1 SGD -> 3.311258 MYR
                "JPY", new BigDecimal("34.5000"),    // 1 JPY -> 0.028986 MYR
                "EUR", new BigDecimal("0.2080"),
                "GBP", new BigDecimal("0.1780"),
                "THB", new BigDecimal("7.7500"),
                "AUD", new BigDecimal("0.3480")      // 1 AUD -> 2.873563 MYR
        ));
    }

    @AfterEach
    void tearDown() {
        // Restore seeded exchange rates & default sync config so shared H2 DB stays isolated
        for (ExchangeRate rate : exchangeRateRepository.findAll()) {
            String key = rate.getFromCurrency().trim() + ":" + rate.getToCurrency().trim();
            BigDecimal original = originalRates.get(key);
            if (original == null) {
                exchangeRateRepository.delete(rate);
            } else {
                rate.setRate(original);
                exchangeRateRepository.save(rate);
            }
        }
        syncConfigRepository.findById(ExchangeSyncConfig.SINGLETON_ID).ifPresent(cfg -> {
            cfg.setEnabled(true);
            cfg.setScheduleMode(ExchangeSyncScheduleMode.DAILY_TIME);
            cfg.setDailyTime("08:00");
            cfg.setIntervalHours(6);
            cfg.setTimezone("Asia/Kuala_Lumpur");
            cfg.setLastSyncedAt(null);
            cfg.setLastSyncStatus("NEVER");
            cfg.setLastSyncMessage(null);
            syncConfigRepository.save(cfg);
        });
    }

    @AfterEach
    void restoreSeededExchangeRates() {
        exchangeRateRepository.findByFromCurrencyAndToCurrency("AUD", "MYR")
                .ifPresent(exchangeRateRepository::delete);
        if (originalRates != null) {
            exchangeRateRepository.findAll().forEach(r -> {
                BigDecimal orig = originalRates.get(r.getFromCurrency() + ":" + r.getToCurrency());
                if (orig != null) {
                    r.setRate(orig);
                    exchangeRateRepository.save(r);
                }
            });
        }
    }

    @Test
    void adminCanConfigureFetchTimeAddNewCurrencySyncLiveRatesAndExposeToMobile() throws Exception {
        // 1. Read default sync config
        mockMvc.perform(get("/api/v1/admin/exchange-rates/sync-config")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.scheduleMode").value("DAILY_TIME"))
                .andExpect(jsonPath("$.dailyTime").value("08:00"))
                .andExpect(jsonPath("$.timezone").value("Asia/Kuala_Lumpur"));

        // 2. Admin updates custom fetch time (09:30 daily)
        mockMvc.perform(put("/api/v1/admin/exchange-rates/sync-config")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enabled", true,
                                "scheduleMode", "DAILY_TIME",
                                "dailyTime", "09:30",
                                "intervalHours", 4,
                                "timezone", "Asia/Kuala_Lumpur"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyTime").value("09:30"))
                .andExpect(jsonPath("$.intervalHours").value(4));

        // 3. Admin fetches live quote for new currency AUD -> MYR
        mockMvc.perform(get("/api/v1/admin/exchange-rates/live-quote")
                        .param("from", "AUD")
                        .param("to", "MYR")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromCurrency").value("AUD"))
                .andExpect(jsonPath("$.toCurrency").value("MYR"))
                .andExpect(jsonPath("$.rate").value(2.873563));

        // 4. Admin adds AUD -> MYR currency pair
        mockMvc.perform(put("/api/v1/admin/exchange-rates")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fromCurrency", "AUD",
                                "toCurrency", "MYR",
                                "rate", 2.90
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromCurrency").value("AUD"))
                .andExpect(jsonPath("$.toCurrency").value("MYR"));

        // 5. Trigger manual live sync -> updates all tracked pairs including newly added AUD
        mockMvc.perform(post("/api/v1/admin/exchange-rates/sync")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(7))
                .andExpect(jsonPath("$.config.lastSyncStatus").value("SUCCESS"));

        // 6. Mobile client GET /api/v1/exchange/rates now receives AUD dynamically!
        mockMvc.perform(get("/api/v1/exchange/rates")
                        .param("base", "MYR")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rates.AUD").exists())
                .andExpect(jsonPath("$.rates.SGD").exists());

        // 7. Admin deletes AUD -> MYR cleanly
        mockMvc.perform(delete("/api/v1/admin/exchange-rates/AUD/MYR")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void isSyncDueHonorsBothDailyTimeAndIntervalHoursSchedules() {
        // DAILY_TIME 09:30 Asia/Kuala_Lumpur (UTC+8) -> 01:30Z
        ExchangeSyncConfig dailyCfg = ExchangeSyncConfig.builder()
                .id(1)
                .enabled(true)
                .scheduleMode(ExchangeSyncScheduleMode.DAILY_TIME)
                .dailyTime("09:30")
                .intervalHours(6)
                .timezone("Asia/Kuala_Lumpur")
                .sourceUrl("https://open.er-api.com/v6/latest/MYR")
                .lastSyncStatus("NEVER")
                .updatedAt(Instant.parse("2026-12-27T00:00:00Z"))
                .build();

        // 09:15 MYT (01:15Z) -> before 09:30 -> NOT due
        assertThat(exchangeRateSyncService.isSyncDue(dailyCfg, Instant.parse("2026-12-27T01:15:00Z"))).isFalse();
        // 09:30 MYT (01:30Z), never synced -> DUE
        assertThat(exchangeRateSyncService.isSyncDue(dailyCfg, Instant.parse("2026-12-27T01:30:00Z"))).isTrue();
        // Already synced at 09:31 MYT -> NOT due again today at 11:00 MYT
        dailyCfg.setLastSyncedAt(Instant.parse("2026-12-27T01:31:00Z"));
        assertThat(exchangeRateSyncService.isSyncDue(dailyCfg, Instant.parse("2026-12-27T03:00:00Z"))).isFalse();
        // Next day at 09:30 MYT -> DUE again
        assertThat(exchangeRateSyncService.isSyncDue(dailyCfg, Instant.parse("2026-12-28T01:30:00Z"))).isTrue();

        // INTERVAL_HOURS (every 4 hours)
        ExchangeSyncConfig intervalCfg = ExchangeSyncConfig.builder()
                .id(1)
                .enabled(true)
                .scheduleMode(ExchangeSyncScheduleMode.INTERVAL_HOURS)
                .dailyTime("08:00")
                .intervalHours(4)
                .timezone("Asia/Kuala_Lumpur")
                .sourceUrl("https://open.er-api.com/v6/latest/MYR")
                .lastSyncedAt(Instant.parse("2026-12-27T00:00:00Z"))
                .lastSyncStatus("SUCCESS")
                .updatedAt(Instant.parse("2026-12-27T00:00:00Z"))
                .build();

        assertThat(exchangeRateSyncService.isSyncDue(intervalCfg, Instant.parse("2026-12-27T03:59:00Z"))).isFalse();
        assertThat(exchangeRateSyncService.isSyncDue(intervalCfg, Instant.parse("2026-12-27T04:00:00Z"))).isTrue();

        // Disabled -> never due
        intervalCfg.setEnabled(false);
        assertThat(exchangeRateSyncService.isSyncDue(intervalCfg, Instant.parse("2026-12-28T00:00:00Z"))).isFalse();
    }

    private String login(String endpoint, String apiKey, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(endpoint)
                        .header(apiKeyProperties.headerName(), apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("accessToken").asString();
    }
}
