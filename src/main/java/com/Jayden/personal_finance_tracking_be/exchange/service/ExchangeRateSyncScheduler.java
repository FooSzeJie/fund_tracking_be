package com.Jayden.personal_finance_tracking_be.exchange.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "app.exchange.sync.scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class ExchangeRateSyncScheduler {

    private final ExchangeRateSyncService exchangeRateSyncService;

    @Scheduled(
            initialDelayString = "${app.exchange.sync.initial-delay-ms:15000}",
            fixedDelayString = "${app.exchange.sync.poll-ms:60000}"
    )
    public void pollExchangeRateSync() {
        exchangeRateSyncService.runScheduledSyncIfDue();
    }
}
