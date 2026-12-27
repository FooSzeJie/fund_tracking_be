package com.Jayden.personal_finance_tracking_be.exchange.service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Fetches live foreign exchange rates from Open ExchangeRate API (no API key required,
 * supports 160+ ISO-4217 currencies including MYR, SGD, USD, JPY, AUD, KRW, TWD, CNY, THB).
 */
@Component
public class OpenErApiFeedClient implements ExchangeRateFeedClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public OpenErApiFeedClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public Map<String, BigDecimal> fetchRatesFromBase(String sourceUrl) {
        try {
            URI uri = URI.create(sourceUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                throw new IllegalArgumentException("FX feed URL must use HTTPS");
            }

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json")
                    .header("User-Agent", "PersonalFinanceTracking-Backend/1.0")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("FX provider returned HTTP " + response.statusCode());
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode ratesNode = root.get("rates");
            if (ratesNode == null || !ratesNode.isObject()) {
                throw new IllegalStateException("FX provider response missing 'rates' object");
            }

            Map<String, BigDecimal> rates = new LinkedHashMap<>();
            ratesNode.properties().forEach(entry -> {
                String code = entry.getKey().trim().toUpperCase(Locale.ROOT);
                JsonNode valueNode = entry.getValue();
                if (code.length() == 3 && valueNode != null && valueNode.isNumber()) {
                    BigDecimal val = valueNode.decimalValue();
                    if (val.compareTo(BigDecimal.ZERO) > 0) {
                        rates.put(code, val);
                    }
                }
            });

            if (rates.isEmpty()) {
                throw new IllegalStateException("FX provider returned no usable currency rates");
            }
            return rates;
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch live FX rates: " + e.getMessage(), e);
        }
    }
}
