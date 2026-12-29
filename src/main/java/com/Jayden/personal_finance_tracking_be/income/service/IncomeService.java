package com.Jayden.personal_finance_tracking_be.income.service;

import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeService;
import com.Jayden.personal_finance_tracking_be.income.dto.CreateIncomeRequest;
import com.Jayden.personal_finance_tracking_be.income.dto.IncomeResponse;
import com.Jayden.personal_finance_tracking_be.income.dto.UpdateIncomeRequest;
import com.Jayden.personal_finance_tracking_be.income.entity.Income;
import com.Jayden.personal_finance_tracking_be.income.repository.IncomeRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IncomeService {

    private final IncomeRepository incomeRepository;
    private final UserRepository userRepository;
    private final ExchangeService exchangeService;

    @Transactional(readOnly = true)
    public List<IncomeResponse> list(UUID userId, LocalDate from, LocalDate to) {
        List<Income> records;
        if (from != null && to != null) {
            if (to.isBefore(from)) {
                throw new BadRequestException("to must not be before from");
            }
            records = incomeRepository.findByUserIdAndIncomeDateBetweenOrderByIncomeDateDescCreatedAtDesc(
                    userId, from, to
            );
        } else {
            records = incomeRepository.findByUserIdOrderByIncomeDateDescCreatedAtDesc(userId);
        }
        return records.stream().map(this::toResponse).toList();
    }

    @Transactional
    public IncomeResponse create(UUID userId, CreateIncomeRequest request) {
        User user = requireUser(userId);
        String currency = MoneyUtils.normalizeCurrency(request.currency());
        BigDecimal amount = MoneyUtils.toStorageScale(request.amount());
        BigDecimal rate = resolveRate(currency, user.getBaseCurrency(), request.exchangeRate());
        BigDecimal baseAmount = amount.multiply(rate).setScale(MoneyUtils.STORAGE_SCALE, RoundingMode.HALF_UP);

        Income entity = Income.builder()
                .user(user)
                .title(request.title())
                .source(request.source())
                .amount(amount)
                .currency(currency)
                .exchangeRate(MoneyUtils.toRateScale(rate))
                .baseAmount(baseAmount)
                .incomeDate(request.incomeDate())
                .note(request.note())
                .build();

        return toResponse(incomeRepository.save(entity));
    }

    @Transactional
    public IncomeResponse update(UUID userId, UUID id, UpdateIncomeRequest request) {
        User user = requireUser(userId);
        Income entity = incomeRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Income not found"));

        if (request.title() != null) {
            if (request.title().isEmpty()) {
                throw new BadRequestException("title must not be blank");
            }
            entity.setTitle(request.title());
        }
        if (request.source() != null) {
            entity.setSource(request.source());
        }
        if (request.incomeDate() != null) {
            entity.setIncomeDate(request.incomeDate());
        }
        if (request.note() != null) {
            entity.setNote(request.note());
        }

        boolean currencyChanged = request.currency() != null
                && !MoneyUtils.normalizeCurrency(request.currency()).equals(entity.getCurrency());
        boolean amountChanged = request.amount() != null;
        boolean rateProvided = request.exchangeRate() != null;

        if (currencyChanged) {
            entity.setCurrency(MoneyUtils.normalizeCurrency(request.currency()));
        }
        if (amountChanged) {
            entity.setAmount(MoneyUtils.toStorageScale(request.amount()));
        }

        if (currencyChanged || amountChanged || rateProvided) {
            BigDecimal rate = rateProvided
                    ? resolveRate(entity.getCurrency(), user.getBaseCurrency(), request.exchangeRate())
                    : (currencyChanged
                            ? resolveRate(entity.getCurrency(), user.getBaseCurrency(), null)
                            : entity.getExchangeRate());
            entity.setExchangeRate(MoneyUtils.toRateScale(rate));
            entity.setBaseAmount(
                    entity.getAmount().multiply(rate).setScale(MoneyUtils.STORAGE_SCALE, RoundingMode.HALF_UP)
            );
        }

        return toResponse(incomeRepository.save(entity));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Income entity = incomeRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Income not found"));
        incomeRepository.delete(entity);
    }

    private BigDecimal resolveRate(String fromCurrency, String baseCurrency, BigDecimal explicitRate) {
        if (fromCurrency.equals(baseCurrency)) {
            return BigDecimal.ONE;
        }
        if (explicitRate != null) {
            return explicitRate;
        }
        return exchangeService.resolveRate(fromCurrency, baseCurrency).rate();
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private IncomeResponse toResponse(Income entity) {
        return new IncomeResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getSource(),
                MoneyUtils.toDisplayScale(entity.getAmount()),
                entity.getCurrency(),
                MoneyUtils.toRateScale(entity.getExchangeRate()),
                entity.getUser().getBaseCurrency(),
                MoneyUtils.toDisplayScale(entity.getBaseAmount()),
                entity.getIncomeDate(),
                entity.getNote(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
