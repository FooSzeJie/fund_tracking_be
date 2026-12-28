package com.Jayden.personal_finance_tracking_be.group.mapper;

import com.Jayden.personal_finance_tracking_be.common.util.MoneyUtils;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupMemberResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupResponse;
import com.Jayden.personal_finance_tracking_be.group.dto.GroupSplitResponse;
import com.Jayden.personal_finance_tracking_be.group.entity.FinanceGroup;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupExpenseSplit;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupMember;
import com.Jayden.personal_finance_tracking_be.group.entity.GroupRole;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class GroupMapper {

    public GroupResponse toResponse(
            FinanceGroup group,
            GroupRole callerRole,
            long memberCount,
            BigDecimal totalSpent
    ) {
        BigDecimal budget = MoneyUtils.toDisplayScale(group.getBudgetAmount());
        BigDecimal spent = MoneyUtils.toDisplayScale(totalSpent);
        BigDecimal remaining = budget.subtract(spent);

        return new GroupResponse(
                group.getId(),
                group.getName(),
                group.getDescription(),
                group.getMode(),
                group.getInviteCode(),
                group.getCurrency(),
                group.getHomeCurrency(),
                budget,
                spent,
                remaining,
                group.getStartDate(),
                group.getEndDate(),
                group.isArchived(),
                group.getOwner().getId(),
                callerRole,
                memberCount,
                group.getCreatedAt(),
                group.getUpdatedAt()
        );
    }

    public GroupMemberResponse toMemberResponse(GroupMember member) {
        return new GroupMemberResponse(
                member.getUser().getId(),
                member.getUser().getDisplayName(),
                member.getUser().getEmail(),
                member.getRole(),
                member.getJoinedAt()
        );
    }

    public GroupSplitResponse toSplitResponse(GroupExpenseSplit split) {
        return new GroupSplitResponse(
                split.getId(),
                split.getExpense().getId(),
                split.getUser().getId(),
                split.getUser().getDisplayName(),
                MoneyUtils.toDisplayScale(split.getShareAmount()),
                split.isSettled(),
                split.getSettledAt()
        );
    }
}
