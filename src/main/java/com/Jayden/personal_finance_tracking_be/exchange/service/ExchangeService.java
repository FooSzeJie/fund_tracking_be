package com.Jayden.personal_finance_tracking_be.exchange.service;

import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.exchange.dto.CurrencyConversionResponse;
import com.Jayden.personal_finance_tracking_be.exchange.dto.ExchangeRatesResponse;
import com.Jayden.personal_finance_tracking_be.exchange.entity.ExchangeRate;
import com.Jayden.personal_finance_tracking_be.exchange.mapper.ExchangeMapper;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeRateRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExchangeService {

    private static final String PIVOT_CURRENCY = "MYR";
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("^[A-Z]{3}$");

    private final ExchangeRateRepository exchangeRateRepository;
    private final UserRepository userRepository;
    private final ExchangeMapper exchangeMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ExchangeRatesResponse getRates(UUID userId, String requestedBase) {
        String baseCurrency;
        if (requestedBase != null && !requestedBase.isBlank()) {
            baseCurrency = validateCurrency(requestedBase, "base");
        } else {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
            baseCurrency = user.getBaseCurrency();
        }

        List<ExchangeRate> allRates = exchangeRateRepository.findAll();
        Set<String> currencies = new TreeSet<>();
        Instant latestUpdatedAt = null;
        for (ExchangeRate rate : allRates) {
            currencies.add(rate.getFromCurrency());
            currencies.add(rate.getToCurrency());
            if (latestUpdatedAt == null || rate.getUpdatedAt().isAfter(latestUpdatedAt)) {
                latestUpdatedAt = rate.getUpdatedAt();
            }
        }

        if (!currencies.contains(baseCurrency)) {
            throw new ResourceNotFoundException("Unsupported base currency: " + baseCurrency);
        }

        Map<String, BigDecimal> ratesMap = new TreeMap<>();
        for (String target : currencies) {
            ResolvedRate resolved = resolveRateInternal(baseCurrency, target, allRates);
            ratesMap.put(target, MoneyUtils.toRateScale(resolved.rate()));
        }

        Instant timestamp = latestUpdatedAt != null ? latestUpdatedAt : clock.instant();
        return exchangeMapper.toRatesResponse(baseCurrency, ratesMap, timestamp);
    }

    @Transactional(readOnly = true)
    public CurrencyConversionResponse convert(String fromCurrency, String toCurrency, BigDecimal amount) {
        String from = validateCurrency(fromCurrency, "from");
        String to = validateCurrency(toCurrency, "to");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("amount must be greater than or equal to 0");
        }

        ResolvedRate resolved = resolveRate(from, to);
        BigDecimal converted = amount.multiply(resolved.rate())
                .setScale(MoneyUtils.DISPLAY_SCALE, RoundingMode.HALF_UP);

        return exchangeMapper.toConversionResponse(
                from,
                to,
                amount,
                resolved.rate(),
                converted,
                resolved.updatedAt()
        );
    }

    @Transactional(readOnly = true)
    public ResolvedRate resolveRate(String fromCurrency, String toCurrency) {
        String from = validateCurrency(fromCurrency, "from");
        String to = validateCurrency(toCurrency, "to");
        if (from.equals(to)) {
            return new ResolvedRate(BigDecimal.ONE.setScale(MoneyUtils.RATE_SCALE, RoundingMode.HALF_UP), clock.instant());
        }

        List<ExchangeRate> allRates = exchangeRateRepository.findAll();
        return resolveRateInternal(from, to, allRates);
    }

    private ResolvedRate resolveRateInternal(String from, String to, List<ExchangeRate> allRates) {
        if (from.equals(to)) {
            return new ResolvedRate(BigDecimal.ONE.setScale(MoneyUtils.RATE_SCALE, RoundingMode.HALF_UP), clock.instant());
        }

        Optional<ExchangeRate> direct = findPair(allRates, from, to);
        if (direct.isPresent()) {
            return new ResolvedRate(MoneyUtils.toRateScale(direct.get().getRate()), direct.get().getUpdatedAt());
        }

        Optional<ExchangeRate> inverse = findPair(allRates, to, from);
        if (inverse.isPresent()) {
            BigDecimal inverted = BigDecimal.ONE.divide(
                    inverse.get().getRate(),
                    MoneyUtils.RATE_SCALE,
                    RoundingMode.HALF_UP
            );
            return new ResolvedRate(inverted, inverse.get().getUpdatedAt());
        }

        // Cross-rate triangulation via pivot currency (MYR)
        Optional<ResolvedRate> fromToPivot = resolveDirectOrInverse(from, PIVOT_CURRENCY, allRates);
        Optional<ResolvedRate> toToPivot = resolveDirectOrInverse(to, PIVOT_CURRENCY, allRates);
        if (fromToPivot.isPresent() && toToPivot.isPresent()) {
            BigDecimal crossRate = fromToPivot.get().rate()
                    .divide(toToPivot.get().rate(), MoneyUtils.RATE_SCALE, RoundingMode.HALF_UP);
            Instant latest = fromToPivot.get().updatedAt().isAfter(toToPivot.get().updatedAt())
                    ? fromToPivot.get().updatedAt()
                    : toToPivot.get().updatedAt();
            return new ResolvedRate(crossRate, latest);
        }

        throw new ResourceNotFoundException("Exchange rate not available for " + from + " to " + to);
    }

    private Optional<ResolvedRate> resolveDirectOrInverse(
            String from,
            String to,
            List<ExchangeRate> allRates
    ) {
        if (from.equals(to)) {
            return Optional.of(new ResolvedRate(
                    BigDecimal.ONE.setScale(MoneyUtils.RATE_SCALE, RoundingMode.HALF_UP),
                    clock.instant()
            ));
        }
        Optional<ExchangeRate> direct = findPair(allRates, from, to);
        if (direct.isPresent()) {
            return Optional.of(new ResolvedRate(direct.get().getRate(), direct.get().getUpdatedAt()));
        }
        Optional<ExchangeRate> inverse = findPair(allRates, to, from);
        if (inverse.isPresent()) {
            BigDecimal inverted = BigDecimal.ONE.divide(
                    inverse.get().getRate(),
                    MoneyUtils.RATE_SCALE,
                    RoundingMode.HALF_UP
            );
            return Optional.of(new ResolvedRate(inverted, inverse.get().getUpdatedAt()));
        }
        return Optional.empty();
    }

    private Optional<ExchangeRate> findPair(List<ExchangeRate> allRates, String from, String to) {
        return allRates.stream()
                .filter(r -> r.getFromCurrency().equals(from) && r.getToCurrency().equals(to))
                .findFirst();
    }

    private String validateCurrency(String raw, String paramName) {
        String normalized = MoneyUtils.normalizeCurrency(raw);
        if (normalized == null || !CURRENCY_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException(paramName + " must be a valid 3-letter ISO-4217 currency code");
        }
        return normalized;
    }

    public record ResolvedRate(BigDecimal rate, Instant updatedAt) {
    }
}
