package com.Jayden.personal_finance_tracking_be.group.service;

import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import com.Jayden.personal_finance_tracking_be.common.exception.ConflictException;
import com.Jayden.personal_finance_tracking_be.common.exception.ForbiddenException;
import com.Jayden.personal_finance_tracking_be.common.exception.ResourceNotFoundException;
import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeService;
import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.entity.ExpenseSplitMode;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.dto.CreateGroupRequest;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupMemberResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSettlementResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSplitResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSummaryResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.JoinGroupRequest;
import com.Jayden.personal_finance_tracking_be.group.dto.SettleSplitRequest;
import com.Jayden.personal_finance_tracking_be.group.dto.UpdateGroupRequest;
import com.Jayden.personal_finance_tracking_be.group.entity.FinanceGroup;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupExpenseSplit;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMember;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMode;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupRole;
import com.Jayden.personal_finance_tracking_be.group.mapper.GroupMapper;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GroupService {

    private static final BigDecimal ONE_CENT = new BigDecimal("0.01");

    private final SecureRandom secureRandom = new SecureRandom();
    private final FinanceGroupRepository financeGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final GroupExpenseSplitRepository groupExpenseSplitRepository;
    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final ExchangeService exchangeService;
    private final GroupMapper groupMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<GroupResponse> listGroups(UUID userId, GroupMode mode, boolean includeArchived) {
        List<GroupMember> memberships = groupMemberRepository.findMembershipsForUser(userId, mode, includeArchived);
        if (memberships.isEmpty()) {
            return List.of();
        }

        List<UUID> groupIds = memberships.stream()
                .map(m -> m.getGroup().getId())
                .distinct()
                .toList();

        Map<UUID, Long> memberCountByGroupId = new HashMap<>();
        for (Object[] row : groupMemberRepository.countMembersByGroupIds(groupIds)) {
            memberCountByGroupId.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Map<UUID, BigDecimal> totalSpentByGroupId = new HashMap<>();
        for (Object[] row : expenseRepository.sumGroupAmountsByGroupIds(groupIds)) {
            totalSpentByGroupId.put((UUID) row[0], (BigDecimal) row[1]);
        }

        return memberships.stream()
                .map(membership -> {
                    FinanceGroup group = membership.getGroup();
                    long memberCount = memberCountByGroupId.getOrDefault(group.getId(), 1L);
                    BigDecimal totalSpent = totalSpentByGroupId.getOrDefault(group.getId(), BigDecimal.ZERO);
                    return groupMapper.toResponse(group, membership.getRole(), memberCount, totalSpent);
                })
                .toList();
    }

    @Transactional
    public GroupResponse createGroup(UUID userId, CreateGroupRequest request) {
        validateDateRange(request.startDate(), request.endDate());

        User owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String inviteCode = request.mode() == GroupMode.SHARED ? generateUniqueInviteCode() : null;

        FinanceGroup group = FinanceGroup.builder()
                .owner(owner)
                .name(request.name())
                .description(request.description())
                .mode(request.mode())
                .inviteCode(inviteCode)
                .currency(MoneyUtils.normalizeCurrency(request.currency()))
                .homeCurrency(request.homeCurrency() != null
                        ? MoneyUtils.normalizeCurrency(request.homeCurrency())
                        : null)
                .budgetAmount(MoneyUtils.toStorageScale(request.budgetAmount()))
                .startDate(request.startDate())
                .endDate(request.endDate())
                .archived(false)
                .build();

        FinanceGroup savedGroup = financeGroupRepository.save(group);

        GroupMember ownerMembership = GroupMember.builder()
                .group(savedGroup)
                .user(owner)
                .role(GroupRole.OWNER)
                .build();
        groupMemberRepository.save(ownerMembership);

        return groupMapper.toResponse(savedGroup, GroupRole.OWNER, 1L, BigDecimal.ZERO);
    }

    @Transactional
    public GroupResponse joinGroup(UUID userId, JoinGroupRequest request) {
        FinanceGroup group = financeGroupRepository
                .findByInviteCodeAndModeAndArchivedFalse(request.inviteCode(), GroupMode.SHARED)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid or expired invitation code"));

        if (groupMemberRepository.existsByGroupIdAndUserId(group.getId(), userId)) {
            throw new ConflictException("You are already a member of this group");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        GroupMember member = GroupMember.builder()
                .group(group)
                .user(user)
                .role(GroupRole.MEMBER)
                .build();
        groupMemberRepository.save(member);

        long memberCount = groupMemberRepository.countByGroupId(group.getId());
        BigDecimal totalSpent = expenseRepository.sumGroupAmountByGroupId(group.getId());
        return groupMapper.toResponse(group, GroupRole.MEMBER, memberCount, totalSpent);
    }

    @Transactional(readOnly = true)
    public GroupResponse getGroup(UUID userId, UUID groupId) {
        GroupMember membership = requireMembership(userId, groupId);
        FinanceGroup group = membership.getGroup();
        long memberCount = groupMemberRepository.countByGroupId(groupId);
        BigDecimal totalSpent = expenseRepository.sumGroupAmountByGroupId(groupId);
        return groupMapper.toResponse(group, membership.getRole(), memberCount, totalSpent);
    }

    @Transactional
    public GroupResponse updateGroup(UUID userId, UUID groupId, UpdateGroupRequest request) {
        FinanceGroup group = requireOwner(userId, groupId);

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new BadRequestException("name must not be blank");
            }
            group.setName(trimmedName);
        }

        if (request.description() != null) {
            group.setDescription(request.description());
        }

        if (request.currency() != null) {
            group.setCurrency(MoneyUtils.normalizeCurrency(request.currency()));
        }

        if (request.homeCurrency() != null) {
            group.setHomeCurrency(MoneyUtils.normalizeCurrency(request.homeCurrency()));
        }

        if (request.budgetAmount() != null) {
            group.setBudgetAmount(MoneyUtils.toStorageScale(request.budgetAmount()));
        }

        LocalDate newStart = request.startDate() != null ? request.startDate() : group.getStartDate();
        LocalDate newEnd = request.endDate() != null ? request.endDate() : group.getEndDate();
        validateDateRange(newStart, newEnd);
        group.setStartDate(newStart);
        group.setEndDate(newEnd);

        if (request.mode() != null && request.mode() != group.getMode()) {
            if (request.mode() == GroupMode.PERSONAL) {
                long memberCount = groupMemberRepository.countByGroupId(groupId);
                if (memberCount > 1) {
                    throw new BadRequestException("Cannot switch to PERSONAL mode while other members remain in the group");
                }
                group.setMode(GroupMode.PERSONAL);
                group.setInviteCode(null);
            } else {
                group.setMode(GroupMode.SHARED);
                group.setInviteCode(generateUniqueInviteCode());
            }
        }

        if (request.isArchived() != null) {
            group.setArchived(request.isArchived());
        }

        FinanceGroup saved = financeGroupRepository.save(group);
        long memberCount = groupMemberRepository.countByGroupId(groupId);
        BigDecimal totalSpent = expenseRepository.sumGroupAmountByGroupId(groupId);
        return groupMapper.toResponse(saved, GroupRole.OWNER, memberCount, totalSpent);
    }

    @Transactional
    public GroupResponse regenerateInviteCode(UUID userId, UUID groupId) {
        FinanceGroup group = requireOwner(userId, groupId);
        if (group.getMode() != GroupMode.SHARED) {
            throw new BadRequestException("Only SHARED groups have an invitation code");
        }

        group.setInviteCode(generateUniqueInviteCode());
        FinanceGroup saved = financeGroupRepository.save(group);
        long memberCount = groupMemberRepository.countByGroupId(groupId);
        BigDecimal totalSpent = expenseRepository.sumGroupAmountByGroupId(groupId);
        return groupMapper.toResponse(saved, GroupRole.OWNER, memberCount, totalSpent);
    }

    @Transactional
    public void deleteGroup(UUID userId, UUID groupId, boolean archiveOnly) {
        FinanceGroup group = requireOwner(userId, groupId);
        if (archiveOnly) {
            group.setArchived(true);
            financeGroupRepository.save(group);
            return;
        }
        financeGroupRepository.delete(group);
    }

    @Transactional(readOnly = true)
    public List<GroupMemberResponse> listMembers(UUID userId, UUID groupId) {
        requireMembership(userId, groupId);
        return groupMemberRepository.findByGroupIdOrderByJoinedAtAsc(groupId)
                .stream()
                .map(groupMapper::toMemberResponse)
                .toList();
    }

    @Transactional
    public void removeOrLeaveMember(UUID callerUserId, UUID groupId, UUID targetUserId) {
        GroupMember callerMembership = requireMembership(callerUserId, groupId);

        if (callerUserId.equals(targetUserId)) {
            if (callerMembership.getRole() == GroupRole.OWNER) {
                throw new BadRequestException("Group owner cannot leave the group; delete or archive it instead");
            }
            groupMemberRepository.delete(callerMembership);
            return;
        }

        if (callerMembership.getRole() != GroupRole.OWNER) {
            throw new ForbiddenException("Only the group owner can remove other members");
        }

        GroupMember targetMembership = groupMemberRepository.findByGroupIdAndUserId(groupId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found in this group"));

        if (targetMembership.getRole() == GroupRole.OWNER) {
            throw new BadRequestException("Group owner cannot be removed");
        }

        groupMemberRepository.delete(targetMembership);
    }

    @Transactional(readOnly = true)
    public GroupSummaryResponse getSummary(UUID userId, UUID groupId) {
        GroupMember membership = requireMembership(userId, groupId);
        FinanceGroup group = membership.getGroup();

        User currentUser = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String homeCurrency = group.getHomeCurrency() != null
                ? group.getHomeCurrency()
                : currentUser.getBaseCurrency();

        BigDecimal groupToHomeRate = group.getCurrency().equals(homeCurrency)
                ? BigDecimal.ONE
                : exchangeService.resolveRate(group.getCurrency(), homeCurrency).rate();

        List<Expense> groupExpenses = expenseRepository.findAllByGroupIdAndUsageMode(groupId, UsageMode.GROUP);

        BigDecimal totalSpent = BigDecimal.ZERO;
        BigDecimal sharedSpent = BigDecimal.ZERO;
        BigDecimal selfPaySpent = BigDecimal.ZERO;
        BigDecimal totalSpentHome = BigDecimal.ZERO;
        Map<UUID, CategoryAggregate> byCategory = new LinkedHashMap<>();

        for (Expense expense : groupExpenses) {
            BigDecimal amountInGroup = expense.getGroupAmount() != null
                    ? expense.getGroupAmount()
                    : expense.getAmount();

            BigDecimal amountInHome;
            if (expense.getUser().getBaseCurrency().equals(homeCurrency)) {
                amountInHome = expense.getBaseAmount();
            } else {
                amountInHome = amountInGroup.multiply(groupToHomeRate)
                        .setScale(MoneyUtils.STORAGE_SCALE, RoundingMode.HALF_UP);
            }

            totalSpent = totalSpent.add(amountInGroup);
            if (expense.getSplitMode() == ExpenseSplitMode.SELF) {
                selfPaySpent = selfPaySpent.add(amountInGroup);
            } else {
                sharedSpent = sharedSpent.add(amountInGroup);
            }
            totalSpentHome = totalSpentHome.add(amountInHome);

            Category category = expense.getCategory();
            CategoryAggregate aggregate = byCategory.computeIfAbsent(
                    category.getId(),
                    ignored -> new CategoryAggregate(category)
            );
            aggregate.add(amountInGroup, amountInHome);
        }

        BigDecimal budgetDisplay = MoneyUtils.toDisplayScale(group.getBudgetAmount());
        BigDecimal spentDisplay = MoneyUtils.toDisplayScale(totalSpent);
        BigDecimal remainingDisplay = budgetDisplay.subtract(spentDisplay);
        boolean hasBudget = budgetDisplay.compareTo(BigDecimal.ZERO) > 0;
        boolean isOverBudget = hasBudget && spentDisplay.compareTo(budgetDisplay) > 0;

        BigDecimal percentUsed = hasBudget
                ? MoneyUtils.percentage(spentDisplay, budgetDisplay)
                : MoneyUtils.toDisplayScale(BigDecimal.ZERO);

        BigDecimal budgetHomeDisplay = MoneyUtils.toDisplayScale(group.getBudgetAmount().multiply(groupToHomeRate));
        BigDecimal spentHomeDisplay = MoneyUtils.toDisplayScale(totalSpentHome);
        BigDecimal remainingHomeDisplay = budgetHomeDisplay.subtract(spentHomeDisplay);

        BigDecimal totalSpentForPct = totalSpent;
        List<GroupSummaryResponse.CategorySpendingItem> categoryItems = byCategory.values().stream()
                .sorted(Comparator.comparing((CategoryAggregate a) -> a.groupTotal).reversed())
                .map(agg -> new GroupSummaryResponse.CategorySpendingItem(
                        agg.category.getId(),
                        agg.category.getName(),
                        agg.category.getIcon(),
                        agg.category.getColor(),
                        MoneyUtils.toDisplayScale(agg.groupTotal),
                        MoneyUtils.toDisplayScale(agg.homeTotal),
                        agg.count,
                        MoneyUtils.percentage(agg.groupTotal, totalSpentForPct)
                ))
                .toList();

        return new GroupSummaryResponse(
                group.getId(),
                group.getName(),
                group.getMode(),
                group.getInviteCode(),
                group.getCurrency(),
                budgetDisplay,
                spentDisplay,
                MoneyUtils.toDisplayScale(sharedSpent),
                MoneyUtils.toDisplayScale(selfPaySpent),
                remainingDisplay,
                percentUsed,
                isOverBudget,
                homeCurrency,
                spentHomeDisplay,
                budgetHomeDisplay,
                remainingHomeDisplay,
                categoryItems
        );
    }

    @Transactional(readOnly = true)
    public GroupSettlementResponse getSettlements(UUID userId, UUID groupId) {
        GroupMember membership = requireMembership(userId, groupId);
        FinanceGroup group = membership.getGroup();

        List<GroupMember> members = groupMemberRepository.findByGroupIdOrderByJoinedAtAsc(groupId);
        List<Expense> expenses = expenseRepository.findAllByGroupIdAndUsageMode(groupId, UsageMode.GROUP);
        List<GroupExpenseSplit> allSplits = groupExpenseSplitRepository.findByExpenseGroupId(groupId);

        Map<UUID, List<GroupExpenseSplit>> splitsByExpenseId = new HashMap<>();
        for (GroupExpenseSplit split : allSplits) {
            splitsByExpenseId.computeIfAbsent(split.getExpense().getId(), ignored -> new ArrayList<>()).add(split);
        }

        Map<UUID, MemberLedger> ledgers = new LinkedHashMap<>();
        for (GroupMember gm : members) {
            ledgers.put(gm.getUser().getId(), new MemberLedger(gm.getUser().getId(), gm.getUser().getDisplayName()));
        }

        BigDecimal totalGroupSpending = BigDecimal.ZERO;
        BigDecimal sharedSpending = BigDecimal.ZERO;
        BigDecimal selfPaySpending = BigDecimal.ZERO;

        for (Expense expense : expenses) {
            BigDecimal expenseAmount = MoneyUtils.toDisplayScale(
                    expense.getGroupAmount() != null ? expense.getGroupAmount() : expense.getAmount()
            );
            totalGroupSpending = totalGroupSpending.add(expenseAmount);

            User payer = expense.getUser();
            MemberLedger payerLedger = ledgers.computeIfAbsent(
                    payer.getId(),
                    ignored -> new MemberLedger(payer.getId(), payer.getDisplayName())
            );
            payerLedger.paid = payerLedger.paid.add(expenseAmount);

            if (expense.getSplitMode() == ExpenseSplitMode.SELF) {
                selfPaySpending = selfPaySpending.add(expenseAmount);
                payerLedger.share = payerLedger.share.add(expenseAmount);
                continue;
            }

            sharedSpending = sharedSpending.add(expenseAmount);
            List<GroupExpenseSplit> explicitSplits = splitsByExpenseId.get(expense.getId());
            if (explicitSplits != null && !explicitSplits.isEmpty()) {
                for (GroupExpenseSplit split : explicitSplits) {
                    User splitUser = split.getUser();
                    BigDecimal share = MoneyUtils.toDisplayScale(split.getShareAmount());
                    MemberLedger splitLedger = ledgers.computeIfAbsent(
                            splitUser.getId(),
                            ignored -> new MemberLedger(splitUser.getId(), splitUser.getDisplayName())
                    );
                    splitLedger.share = splitLedger.share.add(share);
                    if (split.isSettled() && !splitUser.getId().equals(payer.getId())) {
                        splitLedger.settledAdjustment = splitLedger.settledAdjustment.add(share);
                        payerLedger.settledAdjustment = payerLedger.settledAdjustment.subtract(share);
                    }
                }
            } else if (!members.isEmpty()) {
                distributeEqually(expenseAmount, members, ledgers);
            }
        }

        List<GroupSettlementResponse.MemberBalance> memberBalances = new ArrayList<>();
        List<SettlementParticipant> debtors = new ArrayList<>();
        List<SettlementParticipant> creditors = new ArrayList<>();

        for (MemberLedger ledger : ledgers.values()) {
            BigDecimal paid = MoneyUtils.toDisplayScale(ledger.paid);
            BigDecimal share = MoneyUtils.toDisplayScale(ledger.share);
            BigDecimal net = MoneyUtils.toDisplayScale(paid.subtract(share).add(ledger.settledAdjustment));

            memberBalances.add(new GroupSettlementResponse.MemberBalance(
                    ledger.userId,
                    ledger.displayName,
                    paid,
                    share,
                    net
            ));

            if (net.compareTo(BigDecimal.ZERO) < 0) {
                debtors.add(new SettlementParticipant(ledger.userId, ledger.displayName, net.abs()));
            } else if (net.compareTo(BigDecimal.ZERO) > 0) {
                creditors.add(new SettlementParticipant(ledger.userId, ledger.displayName, net));
            }
        }

        debtors.sort(Comparator.comparing((SettlementParticipant p) -> p.remaining).reversed());
        creditors.sort(Comparator.comparing((SettlementParticipant p) -> p.remaining).reversed());

        List<GroupSettlementResponse.SettlementTransfer> transfers = new ArrayList<>();
        int d = 0;
        int c = 0;
        while (d < debtors.size() && c < creditors.size()) {
            SettlementParticipant debtor = debtors.get(d);
            SettlementParticipant creditor = creditors.get(c);

            BigDecimal transferAmount = debtor.remaining.min(creditor.remaining);
            if (transferAmount.compareTo(BigDecimal.ZERO) > 0) {
                transfers.add(new GroupSettlementResponse.SettlementTransfer(
                        debtor.userId,
                        debtor.displayName,
                        creditor.userId,
                        creditor.displayName,
                        MoneyUtils.toDisplayScale(transferAmount)
                ));
                debtor.remaining = debtor.remaining.subtract(transferAmount);
                creditor.remaining = creditor.remaining.subtract(transferAmount);
            }

            if (debtor.remaining.compareTo(BigDecimal.ZERO) <= 0) {
                d++;
            }
            if (creditor.remaining.compareTo(BigDecimal.ZERO) <= 0) {
                c++;
            }
        }

        return new GroupSettlementResponse(
                group.getId(),
                group.getCurrency(),
                MoneyUtils.toDisplayScale(totalGroupSpending),
                MoneyUtils.toDisplayScale(sharedSpending),
                MoneyUtils.toDisplayScale(selfPaySpending),
                memberBalances,
                transfers
        );
    }

    @Transactional
    public GroupSplitResponse settleSplit(
            UUID callerUserId,
            UUID groupId,
            UUID splitId,
            SettleSplitRequest request
    ) {
        GroupMember caller = requireMembership(callerUserId, groupId);
        GroupExpenseSplit split = groupExpenseSplitRepository.findByIdAndExpenseGroupId(splitId, groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense split not found in this group"));

        boolean canModify = caller.getRole() == GroupRole.OWNER
                || split.getUser().getId().equals(callerUserId)
                || split.getExpense().getUser().getId().equals(callerUserId);
        if (!canModify) {
            throw new ForbiddenException("You do not have permission to update this settlement split");
        }

        boolean settled = Boolean.TRUE.equals(request.settled());
        split.setSettled(settled);
        split.setSettledAt(settled ? clock.instant() : null);

        return groupMapper.toSplitResponse(groupExpenseSplitRepository.save(split));
    }

    private void distributeEqually(
            BigDecimal amount,
            List<GroupMember> members,
            Map<UUID, MemberLedger> ledgers
    ) {
        int count = members.size();
        BigDecimal baseShare = amount.divide(BigDecimal.valueOf(count), MoneyUtils.DISPLAY_SCALE, RoundingMode.DOWN);
        BigDecimal distributed = baseShare.multiply(BigDecimal.valueOf(count));
        BigDecimal remainder = amount.subtract(distributed);

        int extraPennies = remainder.divide(ONE_CENT, 0, RoundingMode.HALF_UP).intValue();
        for (int i = 0; i < count; i++) {
            UUID memberUserId = members.get(i).getUser().getId();
            BigDecimal share = i < extraPennies ? baseShare.add(ONE_CENT) : baseShare;
            ledgers.get(memberUserId).share = ledgers.get(memberUserId).share.add(share);
        }
    }

    private GroupMember requireMembership(UUID userId, UUID groupId) {
        if (!financeGroupRepository.existsById(groupId)) {
            throw new ResourceNotFoundException("Group not found");
        }
        return groupMemberRepository.findByGroupIdAndUserId(groupId, userId)
                .orElseThrow(() -> new ForbiddenException("You are not a member of this group"));
    }

    private FinanceGroup requireOwner(UUID userId, UUID groupId) {
        GroupMember membership = requireMembership(userId, groupId);
        if (membership.getRole() != GroupRole.OWNER) {
            throw new ForbiddenException("Only the group owner can perform this action");
        }
        return membership.getGroup();
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BadRequestException("endDate must not be before startDate");
        }
    }

    private String generateUniqueInviteCode() {
        for (int attempt = 0; attempt < 25; attempt++) {
            String candidate = String.valueOf(100000 + secureRandom.nextInt(900000));
            if (!financeGroupRepository.existsByInviteCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate unique invitation code");
    }

    private static final class CategoryAggregate {
        private final Category category;
        private BigDecimal groupTotal = BigDecimal.ZERO;
        private BigDecimal homeTotal = BigDecimal.ZERO;
        private long count = 0;

        private CategoryAggregate(Category category) {
            this.category = category;
        }

        private void add(BigDecimal groupAmount, BigDecimal homeAmount) {
            this.groupTotal = this.groupTotal.add(groupAmount);
            this.homeTotal = this.homeTotal.add(homeAmount);
            this.count++;
        }
    }

    private static final class MemberLedger {
        private final UUID userId;
        private final String displayName;
        private BigDecimal paid = BigDecimal.ZERO;
        private BigDecimal share = BigDecimal.ZERO;
        private BigDecimal settledAdjustment = BigDecimal.ZERO;

        private MemberLedger(UUID userId, String displayName) {
            this.userId = userId;
            this.displayName = displayName;
        }
    }

    private static final class SettlementParticipant {
        private final UUID userId;
        private final String displayName;
        private BigDecimal remaining;

        private SettlementParticipant(UUID userId, String displayName, BigDecimal remaining) {
            this.userId = userId;
            this.displayName = displayName;
            this.remaining = remaining;
        }
    }
}
