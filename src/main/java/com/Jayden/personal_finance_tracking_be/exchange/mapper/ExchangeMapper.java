package com.Jayden.personal_finance_tracking_be.exchange.mapper;

import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.exchange.dto.CurrencyConversionResponse;
import com.Jayden.personal_finance_tracking_be.exchange.dto.ExchangeRatesResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ExchangeMapper {

    public ExchangeRatesResponse toRatesResponse(
            String base,
            Map<String, BigDecimal> rates,
            Instant updatedAt
    ) {
        return new ExchangeRatesResponse(base, rates, updatedAt);
    }

    public CurrencyConversionResponse toConversionResponse(
            String from,
            String to,
            BigDecimal amount,
            BigDecimal rate,
            BigDecimal convertedAmount,
            Instant updatedAt
    ) {
        return new CurrencyConversionResponse(
                from,
                to,
                MoneyUtils.toDisplayScale(amount),
                MoneyUtils.toRateScale(rate),
                MoneyUtils.toDisplayScale(convertedAmount),
                updatedAt
        );
    }
}
