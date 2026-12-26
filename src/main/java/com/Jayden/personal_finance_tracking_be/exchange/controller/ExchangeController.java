package com.Jayden.personal_finance_tracking_be.exchange.controller;

import com.Jayden.personal_finance_tracking_be.exchange.dto.CurrencyConversionResponse;
import com.Jayden.personal_finance_tracking_be.exchange.dto.ExchangeRatesResponse;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/exchange")
@RequiredArgsConstructor
public class ExchangeController {

    private final ExchangeService exchangeService;

    @GetMapping("/rates")
    public ResponseEntity<ExchangeRatesResponse> getExchangeRates(
            @RequestParam(required = false) String base
    ) {
        return ResponseEntity.ok(exchangeService.getRates(SecurityUtils.currentUserId(), base));
    }

    @GetMapping("/convert")
    public ResponseEntity<CurrencyConversionResponse> convertCurrency(
            @RequestParam String from,
            @RequestParam String to,
            @RequestParam BigDecimal amount
    ) {
        return ResponseEntity.ok(exchangeService.convert(from, to, amount));
    }
}
