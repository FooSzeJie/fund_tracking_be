package com.Jayden.personal_finance_tracking_be.expense.service;

import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.common.dto.PagedResponse;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.common.util.YearMonthUtils;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeService;
import com.Jayden.personal_finance_tracking_be.expense.dto.CreateExpenseRequest;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseSplitRequest;
import com.Jayden.personal_finance_tracking_be.expense.dto.UpdateExpenseRequest;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.entity.ExpenseSplitMode;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import com.Jayden.personal_finance_tracking_be.expense.mapper.ExpenseMapper;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.entity.FinanceGroup;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupExpenseSplit;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMember;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupRole;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExpenseService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final FinanceGroupRepository financeGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final GroupExpenseSplitRepository groupExpenseSplitRepository;
    private final ExchangeService exchangeService;
    private final ExpenseMapper expenseMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<ExpenseResponse> listExpenses(
            UUID userId,
            UsageMode usageMode,
            String month,
            LocalDate from,
            LocalDate to,
            UUID categoryId,
            UUID paymentMethodId,
            UUID groupId,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new BadRequestException("page must be greater than or equal to 0");
        }
        int clampedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        if (groupId != null) {
            if (usageMode == UsageMode.DAILY) {
                throw new BadRequestException("groupId cannot be combined with usageMode=DAILY");
            }
            requireGroupMembership(userId, groupId);
        }

        LocalDate rangeStart = from;
        LocalDate rangeEnd = to;
        if (month != null && !month.isBlank()) {
            YearMonth parsedMonth = YearMonthUtils.parseOrThrow(month);
            LocalDate monthStart = parsedMonth.atDay(1);
            LocalDate monthEnd = parsedMonth.atEndOfMonth();
            rangeStart = rangeStart == null || monthStart.isAfter(rangeStart) ? monthStart : rangeStart;
            rangeEnd = rangeEnd == null || monthEnd.isBefore(rangeEnd) ? monthEnd : rangeEnd;
        }
        if (rangeStart != null && rangeEnd != null && rangeEnd.isBefore(rangeStart)) {
            throw new BadRequestException("'to' date must not be before 'from' date");
        }

        final LocalDate finalStart = rangeStart;
        final LocalDate finalEnd = rangeEnd;

        Specification<Expense> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (groupId != null) {
                predicates.add(cb.equal(root.get("group").get("id"), groupId));
                predicates.add(cb.equal(root.get("usageMode"), UsageMode.GROUP));
            } else {
                predicates.add(cb.equal(root.get("user").get("id"), userId));
                if (usageMode != null) {
                    predicates.add(cb.equal(root.get("usageMode"), usageMode));
                }
            }

            if (finalStart != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("expenseDate"), finalStart));
            }
            if (finalEnd != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("expenseDate"), finalEnd));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (paymentMethodId != null) {
                predicates.add(cb.equal(root.get("paymentMethod").get("id"), paymentMethodId));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(
                page,
                clampedSize,
                Sort.by(Sort.Order.desc("expenseDate"), Sort.Order.desc("createdAt"))
        );

        Page<Expense> expensePage = expenseRepository.findAll(spec, pageable);

        Map<UUID, List<GroupExpenseSplit>> splitsByExpenseId = new HashMap<>();
        if (groupId != null) {
            for (GroupExpenseSplit split : groupExpenseSplitRepository.findByExpenseGroupId(groupId)) {
                splitsByExpenseId.computeIfAbsent(split.getExpense().getId(), ignored -> new ArrayList<>()).add(split);
            }
        } else {
            for (Expense expense : expensePage.getContent()) {
                if (expense.getUsageMode() == UsageMode.GROUP) {
                    splitsByExpenseId.put(expense.getId(), groupExpenseSplitRepository.findByExpenseId(expense.getId()));
                }
            }
        }

        Page<ExpenseResponse> mapped = expensePage.map(expense ->
                expenseMapper.toResponse(expense, splitsByExpenseId.getOrDefault(expense.getId(), List.of()))
        );
        return PagedResponse.from(mapped);
    }

    @Transactional
    public ExpenseResponse createExpense(UUID userId, CreateExpenseRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        FinanceGroup group = resolveAndValidateGroup(
                userId,
                request.usageMode(),
                request.groupId(),
                request.splitMode(),
                request.splits()
        );
        ExpenseSplitMode effectiveSplitMode = resolveEffectiveSplitMode(request.usageMode(), request.splitMode());
        Category category = resolveCategory(userId, request.categoryId(), null);
        PaymentMethod paymentMethod = resolvePaymentMethod(userId, request.paymentMethodId(), null);

        ConversionResult conversion = computeConversion(
                user,
                group,
                request.usageMode(),
                request.amount(),
                request.currency(),
                request.exchangeRate()
        );

        Expense expense = Expense.builder()
                .user(user)
                .usageMode(request.usageMode())
                .splitMode(effectiveSplitMode)
                .group(group)
                .category(category)
                .paymentMethod(paymentMethod)
                .amount(MoneyUtils.toStorageScale(request.amount()))
                .currency(conversion.currency())
                .exchangeRate(conversion.exchangeRate())
                .baseAmount(conversion.baseAmount())
                .groupAmount(conversion.groupAmount())
                .expenseDate(request.expenseDate())
                .title(request.title())
                .note(request.note())
                .build();

        Expense saved = expenseRepository.save(expense);
        List<GroupExpenseSplit> savedSplits = effectiveSplitMode == ExpenseSplitMode.SELF
                ? List.of()
                : saveSplitsIfProvided(saved, group, request.splits());

        if (group != null) {
            group.setUpdatedAt(clock.instant());
            financeGroupRepository.save(group);
        }

        return expenseMapper.toResponse(saved, savedSplits);
    }

    @Transactional(readOnly = true)
    public ExpenseResponse getExpense(UUID userId, UUID expenseId) {
        Expense expense = expenseRepository.findWithDetailsById(expenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found"));

        verifyReadAccess(userId, expense);
        List<GroupExpenseSplit> splits = expense.getUsageMode() == UsageMode.GROUP
                ? groupExpenseSplitRepository.findByExpenseId(expense.getId())
                : List.of();
        return expenseMapper.toResponse(expense, splits);
    }

    @Transactional
    public ExpenseResponse updateExpense(UUID userId, UUID expenseId, UpdateExpenseRequest request) {
        Expense existing = expenseRepository.findWithDetailsById(expenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found"));

        verifyWriteAccess(userId, existing);

        FinanceGroup previousGroup = existing.getGroup();
        FinanceGroup targetGroup = resolveAndValidateGroup(
                userId,
                request.usageMode(),
                request.groupId(),
                request.splitMode(),
                request.splits()
        );
        ExpenseSplitMode effectiveSplitMode = resolveEffectiveSplitMode(request.usageMode(), request.splitMode());
        Category category = resolveCategory(userId, request.categoryId(), existing.getCategory().getId());
        PaymentMethod paymentMethod = resolvePaymentMethod(
                userId,
                request.paymentMethodId(),
                existing.getPaymentMethod().getId()
        );

        ConversionResult conversion = computeConversion(
                existing.getUser(),
                targetGroup,
                request.usageMode(),
                request.amount(),
                request.currency(),
                request.exchangeRate()
        );

        existing.setUsageMode(request.usageMode());
        existing.setSplitMode(effectiveSplitMode);
        existing.setGroup(targetGroup);
        existing.setCategory(category);
        existing.setPaymentMethod(paymentMethod);
        existing.setAmount(MoneyUtils.toStorageScale(request.amount()));
        existing.setCurrency(conversion.currency());
        existing.setExchangeRate(conversion.exchangeRate());
        existing.setBaseAmount(conversion.baseAmount());
        existing.setGroupAmount(conversion.groupAmount());
        existing.setExpenseDate(request.expenseDate());
        existing.setTitle(request.title());
        existing.setNote(request.note());

        Expense saved = expenseRepository.save(existing);

        groupExpenseSplitRepository.deleteByExpenseId(saved.getId());
        groupExpenseSplitRepository.flush();
        List<GroupExpenseSplit> savedSplits = effectiveSplitMode == ExpenseSplitMode.SELF
                ? List.of()
                : saveSplitsIfProvided(saved, targetGroup, request.splits());

        touchGroup(previousGroup);
        if (targetGroup != null && (previousGroup == null || !previousGroup.getId().equals(targetGroup.getId()))) {
            touchGroup(targetGroup);
        }

        return expenseMapper.toResponse(saved, savedSplits);
    }

    @Transactional
    public void deleteExpense(UUID userId, UUID expenseId) {
        Expense existing = expenseRepository.findWithDetailsById(expenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found"));

        verifyWriteAccess(userId, existing);
        FinanceGroup group = existing.getGroup();

        expenseRepository.delete(existing);
        touchGroup(group);
    }

    private ExpenseSplitMode resolveEffectiveSplitMode(UsageMode usageMode, ExpenseSplitMode requested) {
        if (usageMode != UsageMode.GROUP) {
            return ExpenseSplitMode.SHARED;
        }
        return requested != null ? requested : ExpenseSplitMode.SHARED;
    }

    private FinanceGroup resolveAndValidateGroup(
            UUID userId,
            UsageMode usageMode,
            UUID groupId,
            ExpenseSplitMode splitMode,
            List<ExpenseSplitRequest> splits
    ) {
        if (usageMode == UsageMode.DAILY) {
            if (groupId != null) {
                throw new BadRequestException("groupId must be null when usageMode is DAILY");
            }
            if (splits != null && !splits.isEmpty()) {
                throw new BadRequestException("splits are only supported for GROUP expenses");
            }
            return null;
        }

        if (groupId == null) {
            throw new BadRequestException("groupId is required when usageMode is GROUP");
        }

        if (splitMode == ExpenseSplitMode.SELF && splits != null && !splits.isEmpty()) {
            throw new BadRequestException("splits cannot be provided when splitMode is SELF");
        }

        FinanceGroup group = requireGroupMembership(userId, groupId).getGroup();
        if (group.isArchived()) {
            throw new BadRequestException("Cannot record expenses in an archived group");
        }
        return group;
    }

    private Category resolveCategory(UUID userId, UUID categoryId, UUID existingCategoryId) {
        Category category = categoryRepository.findAccessibleById(categoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        if (category.isArchived() && !categoryId.equals(existingCategoryId)) {
            throw new BadRequestException("Cannot use an archived category");
        }
        return category;
    }

    private PaymentMethod resolvePaymentMethod(UUID userId, UUID paymentMethodId, UUID existingPaymentMethodId) {
        PaymentMethod paymentMethod = paymentMethodRepository.findAccessibleById(paymentMethodId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment method not found"));
        if (paymentMethod.isArchived() && !paymentMethodId.equals(existingPaymentMethodId)) {
            throw new BadRequestException("Cannot use an archived payment method");
        }
        return paymentMethod;
    }

    private ConversionResult computeConversion(
            User owner,
            FinanceGroup group,
            UsageMode usageMode,
            BigDecimal amount,
            String requestedCurrency,
            BigDecimal requestedExchangeRate
    ) {
        String defaultCurrency = usageMode == UsageMode.GROUP && group != null
                ? group.getCurrency()
                : owner.getBaseCurrency();
        String currency = requestedCurrency != null
                ? MoneyUtils.normalizeCurrency(requestedCurrency)
                : defaultCurrency;

        String baseCurrency = owner.getBaseCurrency();
        BigDecimal exchangeRate;
        if (currency.equals(baseCurrency)) {
            exchangeRate = BigDecimal.ONE.setScale(MoneyUtils.RATE_SCALE, RoundingMode.HALF_UP);
        } else if (requestedExchangeRate != null) {
            exchangeRate = MoneyUtils.toRateScale(requestedExchangeRate);
        } else {
            exchangeRate = exchangeService.resolveRate(currency, baseCurrency).rate();
        }

        BigDecimal baseAmount = amount.multiply(exchangeRate)
                .setScale(MoneyUtils.STORAGE_SCALE, RoundingMode.HALF_UP);

        BigDecimal groupAmount = null;
        if (usageMode == UsageMode.GROUP && group != null) {
            String groupCurrency = group.getCurrency();
            if (currency.equals(groupCurrency)) {
                groupAmount = MoneyUtils.toStorageScale(amount);
            } else if (groupCurrency.equals(baseCurrency)) {
                groupAmount = baseAmount;
            } else {
                BigDecimal toGroupRate = exchangeService.resolveRate(currency, groupCurrency).rate();
                groupAmount = amount.multiply(toGroupRate)
                        .setScale(MoneyUtils.STORAGE_SCALE, RoundingMode.HALF_UP);
            }
        }

        return new ConversionResult(currency, exchangeRate, baseAmount, groupAmount);
    }

    private List<GroupExpenseSplit> saveSplitsIfProvided(
            Expense expense,
            FinanceGroup group,
            List<ExpenseSplitRequest> splitRequests
    ) {
        if (group == null || splitRequests == null || splitRequests.isEmpty()) {
            return List.of();
        }

        List<GroupMember> groupMembers = groupMemberRepository.findByGroupIdOrderByJoinedAtAsc(group.getId());
        Map<UUID, User> memberUsersById = new HashMap<>();
        for (GroupMember gm : groupMembers) {
            memberUsersById.put(gm.getUser().getId(), gm.getUser());
        }

        Set<UUID> seenUsers = new HashSet<>();
        BigDecimal totalSplit = BigDecimal.ZERO;
        List<GroupExpenseSplit> entities = new ArrayList<>();

        for (ExpenseSplitRequest item : splitRequests) {
            if (!seenUsers.add(item.userId())) {
                throw new BadRequestException("Duplicate userId in expense splits");
            }
            User memberUser = memberUsersById.get(item.userId());
            if (memberUser == null) {
                throw new BadRequestException("Split user " + item.userId() + " is not a member of this group");
            }

            BigDecimal share = MoneyUtils.toStorageScale(item.shareAmount());
            totalSplit = totalSplit.add(share);
            entities.add(GroupExpenseSplit.builder()
                    .expense(expense)
                    .user(memberUser)
                    .shareAmount(share)
                    .settled(false)
                    .build());
        }

        BigDecimal expectedGroupTotal = MoneyUtils.toDisplayScale(expense.getGroupAmount());
        BigDecimal actualSplitTotal = MoneyUtils.toDisplayScale(totalSplit);
        if (expectedGroupTotal.compareTo(actualSplitTotal) != 0) {
            throw new BadRequestException(
                    "Split amounts total (" + actualSplitTotal + ") must equal group amount (" + expectedGroupTotal + ")"
            );
        }

        return groupExpenseSplitRepository.saveAll(entities);
    }

    private GroupMember requireGroupMembership(UUID userId, UUID groupId) {
        if (!financeGroupRepository.existsById(groupId)) {
            throw new ResourceNotFoundException("Group not found");
        }
        return groupMemberRepository.findByGroupIdAndUserId(groupId, userId)
                .orElseThrow(() -> new ForbiddenException("You are not a member of this group"));
    }

    private void verifyReadAccess(UUID userId, Expense expense) {
        if (expense.getUsageMode() == UsageMode.DAILY) {
            if (!expense.getUser().getId().equals(userId)) {
                throw new ResourceNotFoundException("Expense not found");
            }
            return;
        }
        requireGroupMembership(userId, expense.getGroup().getId());
    }

    private void verifyWriteAccess(UUID userId, Expense expense) {
        if (expense.getUsageMode() == UsageMode.DAILY) {
            if (!expense.getUser().getId().equals(userId)) {
                throw new ResourceNotFoundException("Expense not found");
            }
            return;
        }

        GroupMember membership = requireGroupMembership(userId, expense.getGroup().getId());
        boolean isCreator = expense.getUser().getId().equals(userId);
        boolean isGroupOwner = membership.getRole() == GroupRole.OWNER;
        if (!isCreator && !isGroupOwner) {
            throw new ForbiddenException("Only the expense creator or group owner can modify this group expense");
        }
    }

    private void touchGroup(FinanceGroup group) {
        if (group != null) {
            group.setUpdatedAt(clock.instant());
            financeGroupRepository.save(group);
        }
    }

    private record ConversionResult(
            String currency,
            BigDecimal exchangeRate,
            BigDecimal baseAmount,
            BigDecimal groupAmount
    ) {
    }
}
