package com.Jayden.personal_finance_tracking_be.fixedexpense.service;

import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeService;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import com.Jayden.personal_finance_tracking_be.expense.mapper.ExpenseMapper;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.ApplyFixedExpensesResponse;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.CreateFixedExpenseRequest;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.FixedExpenseResponse;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.UpdateFixedExpenseRequest;
import com.Jayden.personal_finance_tracking_be.fixedexpense.entity.FixedExpense;
import com.Jayden.personal_finance_tracking_be.fixedexpense.entity.FixedExpenseApplication;
import com.Jayden.personal_finance_tracking_be.fixedexpense.repository.FixedExpenseApplicationRepository;
import com.Jayden.personal_finance_tracking_be.fixedexpense.repository.FixedExpenseRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FixedExpenseService {

    private final FixedExpenseRepository fixedExpenseRepository;
    private final FixedExpenseApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ExpenseRepository expenseRepository;
    private final ExchangeService exchangeService;
    private final ExpenseMapper expenseMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<FixedExpenseResponse> list(UUID userId) {
        return fixedExpenseRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public FixedExpenseResponse create(UUID userId, CreateFixedExpenseRequest request) {
        User user = requireUser(userId);
        Category category = requireAccessibleCategory(userId, request.categoryId());
        PaymentMethod paymentMethod = requireAccessiblePaymentMethod(userId, request.paymentMethodId());

        FixedExpense entity = FixedExpense.builder()
                .user(user)
                .category(category)
                .paymentMethod(paymentMethod)
                .title(request.title())
                .amount(MoneyUtils.toStorageScale(request.amount()))
                .currency(MoneyUtils.normalizeCurrency(request.currency()))
                .dayOfMonth(request.dayOfMonth().shortValue())
                .active(Boolean.TRUE.equals(request.active()))
                .note(request.note())
                .build();

        FixedExpense saved = fixedExpenseRepository.save(entity);

        if (saved.isActive()) {
            YearMonth currentMonth = YearMonth.now(clock.withZone(ZoneOffset.UTC));
            applySingleIfNeeded(user, saved, currentMonth);
        }

        return toResponse(saved);
    }

    @Transactional
    public FixedExpenseResponse update(UUID userId, UUID id, UpdateFixedExpenseRequest request) {
        User user = requireUser(userId);
        FixedExpense entity = fixedExpenseRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Fixed expense not found"));

        if (request.categoryId() != null) {
            entity.setCategory(requireAccessibleCategory(userId, request.categoryId()));
        }
        if (request.paymentMethodId() != null) {
            entity.setPaymentMethod(requireAccessiblePaymentMethod(userId, request.paymentMethodId()));
        }
        if (request.title() != null) {
            if (request.title().isEmpty()) {
                throw new BadRequestException("title must not be blank");
            }
            entity.setTitle(request.title());
        }
        if (request.amount() != null) {
            entity.setAmount(MoneyUtils.toStorageScale(request.amount()));
        }
        if (request.currency() != null) {
            entity.setCurrency(MoneyUtils.normalizeCurrency(request.currency()));
        }
        if (request.dayOfMonth() != null) {
            entity.setDayOfMonth(request.dayOfMonth().shortValue());
        }
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        if (request.note() != null) {
            entity.setNote(request.note());
        }

        FixedExpense saved = fixedExpenseRepository.save(entity);
        if (saved.isActive()) {
            YearMonth currentMonth = YearMonth.now(clock.withZone(ZoneOffset.UTC));
            applySingleIfNeeded(user, saved, currentMonth);
        }

        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        FixedExpense entity = fixedExpenseRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Fixed expense not found"));
        applicationRepository.deleteByFixedExpenseId(entity.getId());
        fixedExpenseRepository.delete(entity);
    }

    @Transactional
    public ApplyFixedExpensesResponse applyForMonth(UUID userId, String rawYearMonth) {
        YearMonth ym = parseYearMonthOrCurrent(rawYearMonth);
        String ymStr = ym.toString();
        User user = requireUser(userId);

        List<FixedExpense> activeItems = fixedExpenseRepository
                .findByUserIdAndActiveTrueOrderByDayOfMonthAscCreatedAtAsc(userId);
        if (activeItems.isEmpty()) {
            return new ApplyFixedExpensesResponse(ymStr, 0, List.of());
        }

        List<UUID> ids = activeItems.stream().map(FixedExpense::getId).toList();
        Set<UUID> alreadyAppliedIds = applicationRepository
                .findByFixedExpenseIdInAndYearMonth(ids, ymStr)
                .stream()
                .map(app -> app.getFixedExpense().getId())
                .collect(Collectors.toSet());

        List<ExpenseResponse> created = new ArrayList<>();
        for (FixedExpense item : activeItems) {
            if (alreadyAppliedIds.contains(item.getId())) {
                continue;
            }
            Expense createdExpense = createExpenseForMonth(user, item, ym);
            created.add(expenseMapper.toResponse(createdExpense, List.of()));
        }

        return new ApplyFixedExpensesResponse(ymStr, created.size(), created);
    }

    private void applySingleIfNeeded(User user, FixedExpense item, YearMonth ym) {
        if (applicationRepository.existsByFixedExpenseIdAndYearMonth(item.getId(), ym.toString())) {
            return;
        }
        createExpenseForMonth(user, item, ym);
    }

    private Expense createExpenseForMonth(User user, FixedExpense item, YearMonth ym) {
        int clampedDay = Math.min(Math.max(item.getDayOfMonth(), 1), ym.lengthOfMonth());
        LocalDate expenseDate = ym.atDay(clampedDay);

        String baseCurrency = user.getBaseCurrency();
        BigDecimal rate = item.getCurrency().equals(baseCurrency)
                ? BigDecimal.ONE
                : exchangeService.resolveRate(item.getCurrency(), baseCurrency).rate();
        BigDecimal baseAmount = item.getAmount()
                .multiply(rate)
                .setScale(MoneyUtils.STORAGE_SCALE, RoundingMode.HALF_UP);

        Expense expense = Expense.builder()
                .user(user)
                .usageMode(UsageMode.DAILY)
                .group(null)
                .category(item.getCategory())
                .paymentMethod(item.getPaymentMethod())
                .amount(item.getAmount())
                .currency(item.getCurrency())
                .exchangeRate(MoneyUtils.toRateScale(rate))
                .baseAmount(baseAmount)
                .groupAmount(null)
                .expenseDate(expenseDate)
                .title(item.getTitle())
                .note(item.getNote())
                .build();
        Expense savedExpense = expenseRepository.save(expense);

        FixedExpenseApplication application = FixedExpenseApplication.builder()
                .fixedExpense(item)
                .yearMonth(ym.toString())
                .expense(savedExpense)
                .build();
        applicationRepository.save(application);

        return savedExpense;
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private Category requireAccessibleCategory(UUID userId, UUID categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        boolean accessible = category.isSystem()
                || (category.getUser() != null && category.getUser().getId().equals(userId));
        if (!accessible) {
            throw new ResourceNotFoundException("Category not found");
        }
        return category;
    }

    private PaymentMethod requireAccessiblePaymentMethod(UUID userId, UUID paymentMethodId) {
        PaymentMethod pm = paymentMethodRepository.findById(paymentMethodId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment method not found"));
        boolean accessible = pm.isSystem()
                || (pm.getUser() != null && pm.getUser().getId().equals(userId));
        if (!accessible) {
            throw new ResourceNotFoundException("Payment method not found");
        }
        return pm;
    }

    private YearMonth parseYearMonthOrCurrent(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return YearMonth.now(clock.withZone(ZoneOffset.UTC));
        }
        try {
            return YearMonth.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("yearMonth must be in YYYY-MM format");
        }
    }

    private FixedExpenseResponse toResponse(FixedExpense item) {
        return new FixedExpenseResponse(
                item.getId(),
                item.getCategory().getId(),
                item.getCategory().getName(),
                item.getCategory().getIcon(),
                item.getCategory().getColor(),
                item.getPaymentMethod().getId(),
                item.getPaymentMethod().getName(),
                item.getPaymentMethod().getIcon(),
                item.getTitle(),
                MoneyUtils.toDisplayScale(item.getAmount()),
                item.getCurrency(),
                item.getDayOfMonth(),
                item.isActive(),
                item.getNote(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}
