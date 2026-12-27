package com.Jayden.personal_finance_tracking_be.exchange.service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * External FX feed abstraction returning live rates keyed by 3-letter ISO-4217 currency code
 * relative to the requested pivot base currency (e.g., 1 MYR = rates.get("SGD") SGD).
 */
public interface ExchangeRateFeedClient {

    /**
     * Fetches a map of {@code targetCurrency -> unitsPerOneBase} from the configured online FX provider.
     */
    Map<String, BigDecimal> fetchRatesFromBase(String sourceUrl);
}
