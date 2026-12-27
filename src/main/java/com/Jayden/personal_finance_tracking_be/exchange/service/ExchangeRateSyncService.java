package com.Jayden.personal_finance_tracking_be.exchange.service;

import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeRateResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeSyncConfigResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeSyncResultResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminLiveRateQuoteResponse;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeRate;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeSyncConfig;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeSyncScheduleMode;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeRateRepository;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeSyncConfigRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeRateSyncService {

    private static final String DEFAULT_SOURCE_URL = "https://open.er-api.com/v6/latest/MYR";
    private static final String DEFAULT_TIMEZONE = "Asia/Kuala_Lumpur";
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("^[A-Z]{3}$");

    private final ExchangeRateRepository exchangeRateRepository;
    private final ExchangeSyncConfigRepository syncConfigRepository;
    private final ExchangeRateFeedClient feedClient;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AdminExchangeSyncConfigResponse getSyncConfig() {
        return toConfigResponse(loadOrDefaultConfig());
    }

    @Transactional
    public AdminExchangeSyncConfigResponse updateSyncConfig(AdminExchangeSyncConfigResponse.UpdateRequest request) {
        String normalizedTz = request.timezone().trim();
        try {
            ZoneId.of(normalizedTz);
        } catch (Exception e) {
            throw new BadRequestException("Invalid IANA timezone: " + normalizedTz);
        }

        ExchangeSyncConfig config = syncConfigRepository.findById(ExchangeSyncConfig.SINGLETON_ID)
                .orElseGet(this::buildDefaultConfig);
        config.setEnabled(Boolean.TRUE.equals(request.enabled()));
        config.setScheduleMode(request.scheduleMode());
        config.setDailyTime(request.dailyTime().trim());
        config.setIntervalHours(request.intervalHours());
        config.setTimezone(normalizedTz);
        config.setUpdatedAt(clock.instant());

        return toConfigResponse(syncConfigRepository.save(config));
    }

    /**
     * Fetches live online FX rates and updates every currency pair tracked in {@code exchange_rates}.
     * On provider failure, existing database rates are preserved untouched and the error is recorded.
     */
    @Transactional
    public AdminExchangeSyncResultResponse syncNow() {
        ExchangeSyncConfig config = syncConfigRepository.findById(ExchangeSyncConfig.SINGLETON_ID)
                .orElseGet(this::buildDefaultConfig);
        Instant now = clock.instant();

        int updatedCount = 0;
        int skippedCount = 0;

        try {
            Map<String, BigDecimal> feedRatesFromBase = feedClient.fetchRatesFromBase(config.getSourceUrl());
            List<ExchangeRate> trackedRates = exchangeRateRepository.findAll();

            for (ExchangeRate pair : trackedRates) {
                String from = pair.getFromCurrency().trim().toUpperCase(Locale.ROOT);
                String to = pair.getToCurrency().trim().toUpperCase(Locale.ROOT);
                BigDecimal computed = computePairRate(from, to, feedRatesFromBase);
                if (computed != null && computed.compareTo(BigDecimal.ZERO) > 0) {
                    pair.setRate(computed.setScale(8, RoundingMode.HALF_UP));
                    pair.setUpdatedAt(now);
                    exchangeRateRepository.save(pair);
                    updatedCount++;
                } else {
                    skippedCount++;
                }
            }

            config.setLastSyncedAt(now);
            config.setLastSyncStatus("SUCCESS");
            config.setLastSyncMessage(
                    skippedCount == 0
                            ? "Synced " + updatedCount + " exchange rate(s)"
                            : "Synced " + updatedCount + " rate(s), skipped " + skippedCount
            );
            config.setUpdatedAt(now);
            syncConfigRepository.save(config);
        } catch (Exception e) {
            log.warn("Online FX rate sync failed: {}", e.getMessage());
            config.setLastSyncStatus("FAILED");
            config.setLastSyncMessage(truncateMessage(e.getMessage()));
            config.setUpdatedAt(now);
            syncConfigRepository.save(config);
            throw new IllegalStateException("Online FX sync failed: " + e.getMessage(), e);
        }

        List<AdminExchangeRateResponse> updatedRates = exchangeRateRepository.findAll().stream()
                .sorted(Comparator.comparing(ExchangeRate::getFromCurrency)
                        .thenComparing(ExchangeRate::getToCurrency))
                .map(this::toRateResponse)
                .toList();

        return new AdminExchangeSyncResultResponse(
                updatedCount,
                skippedCount,
                toConfigResponse(config),
                updatedRates
        );
    }

    /**
     * Fetches a live online quote for any currency pair (e.g. when adding AUD -> MYR in Dashboard)
     * without mutating the database yet.
     */
    @Transactional(readOnly = true)
    public AdminLiveRateQuoteResponse lookupLiveRate(String fromCurrency, String toCurrency) {
        String from = normalizeAndValidateCurrency(fromCurrency, "from");
        String to = normalizeAndValidateCurrency(
                (toCurrency == null || toCurrency.isBlank()) ? "MYR" : toCurrency,
                "to"
        );
        if (from.equals(to)) {
            throw new BadRequestException("from and to currencies must be different");
        }

        ExchangeSyncConfig config = loadOrDefaultConfig();
        Map<String, BigDecimal> feedRates = feedClient.fetchRatesFromBase(config.getSourceUrl());
        BigDecimal computed = computePairRate(from, to, feedRates);
        if (computed == null) {
            throw new ResourceNotFoundException("Live rate not available from online provider for " + from + " -> " + to);
        }

        return new AdminLiveRateQuoteResponse(
                from,
                to,
                computed.setScale(6, RoundingMode.HALF_UP),
                clock.instant(),
                config.getSourceUrl()
        );
    }

    /**
     * Called periodically by {@link ExchangeRateSyncScheduler}. Triggers {@link #syncNow()}
     * only when auto-sync is enabled and the admin-configured fetch schedule is due.
     */
    @Transactional
    public boolean runScheduledSyncIfDue() {
        ExchangeSyncConfig config = loadOrDefaultConfig();
        if (!isSyncDue(config, clock.instant())) {
            return false;
        }
        try {
            syncNow();
            return true;
        } catch (Exception e) {
            log.warn("Scheduled FX sync attempt failed (will retry on next cycle): {}", e.getMessage());
            return false;
        }
    }

    public boolean isSyncDue(ExchangeSyncConfig config, Instant now) {
        if (!config.isEnabled()) {
            return false;
        }
        Instant lastSynced = config.getLastSyncedAt();
        if (config.getScheduleMode() == ExchangeSyncScheduleMode.INTERVAL_HOURS) {
            if (lastSynced == null) {
                return true;
            }
            long requiredMinutes = config.getIntervalHours() * 60L;
            return Duration.between(lastSynced, now).toMinutes() >= requiredMinutes;
        }

        // DAILY_TIME mode: run once per day once local time reaches configured HH:mm
        ZoneId zone;
        try {
            zone = ZoneId.of(config.getTimezone());
        } catch (Exception e) {
            zone = ZoneId.of(DEFAULT_TIMEZONE);
        }
        LocalTime targetTime = LocalTime.parse(config.getDailyTime());
        ZonedDateTime nowLocal = now.atZone(zone);
        if (nowLocal.toLocalTime().isBefore(targetTime)) {
            return false;
        }
        if (lastSynced == null) {
            return true;
        }
        ZonedDateTime lastLocal = lastSynced.atZone(zone);
        LocalDate today = nowLocal.toLocalDate();
        if (lastLocal.toLocalDate().isBefore(today)) {
            return true;
        }
        // If admin moved dailyTime later in the same day, allow syncing at the newly scheduled time.
        return lastLocal.toLocalTime().isBefore(targetTime);
    }

    /**
     * Feed map stores units per 1 pivot base (e.g. 1 MYR = rates[X] X).
     * Therefore: 1 FROM -> TO = rates[TO] / rates[FROM].
     */
    private BigDecimal computePairRate(String from, String to, Map<String, BigDecimal> feedRates) {
        BigDecimal baseToFrom = feedRates.get(from);
        BigDecimal baseToTo = feedRates.get(to);
        if (baseToFrom == null || baseToTo == null
                || baseToFrom.compareTo(BigDecimal.ZERO) <= 0
                || baseToTo.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return baseToTo.divide(baseToFrom, 8, RoundingMode.HALF_UP);
    }

    private ExchangeSyncConfig loadOrDefaultConfig() {
        return syncConfigRepository.findById(ExchangeSyncConfig.SINGLETON_ID)
                .orElseGet(this::buildDefaultConfig);
    }

    private ExchangeSyncConfig buildDefaultConfig() {
        return ExchangeSyncConfig.builder()
                .id(ExchangeSyncConfig.SINGLETON_ID)
                .enabled(true)
                .scheduleMode(ExchangeSyncScheduleMode.DAILY_TIME)
                .dailyTime("08:00")
                .intervalHours(6)
                .timezone(DEFAULT_TIMEZONE)
                .sourceUrl(DEFAULT_SOURCE_URL)
                .lastSyncStatus("NEVER")
                .updatedAt(clock.instant())
                .build();
    }

    private String normalizeAndValidateCurrency(String raw, String field) {
        String normalized = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!CURRENCY_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException(field + " must be a 3-letter ISO-4217 currency code");
        }
        return normalized;
    }

    private String truncateMessage(String raw) {
        if (raw == null || raw.isBlank()) return "Unknown sync error";
        String trimmed = raw.trim();
        return trimmed.length() <= 240 ? trimmed : trimmed.substring(0, 240);
    }

    private AdminExchangeSyncConfigResponse toConfigResponse(ExchangeSyncConfig config) {
        return new AdminExchangeSyncConfigResponse(
                config.isEnabled(),
                config.getScheduleMode(),
                config.getDailyTime(),
                config.getIntervalHours(),
                config.getTimezone(),
                config.getSourceUrl(),
                config.getLastSyncedAt(),
                config.getLastSyncStatus(),
                config.getLastSyncMessage(),
                config.getUpdatedAt()
        );
    }

    private AdminExchangeRateResponse toRateResponse(ExchangeRate rate) {
        return new AdminExchangeRateResponse(
                rate.getId(),
                rate.getFromCurrency().trim().toUpperCase(Locale.ROOT),
                rate.getToCurrency().trim().toUpperCase(Locale.ROOT),
                rate.getRate().setScale(6, RoundingMode.HALF_UP),
                rate.getUpdatedAt()
        );
    }
}
