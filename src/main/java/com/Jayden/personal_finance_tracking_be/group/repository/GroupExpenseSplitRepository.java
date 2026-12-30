package com.Jayden.personal_finance_tracking_be.group.repository;

import com.Jayden.personal_finance_tracking_be.group.entity.GroupExpenseSplit;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GroupExpenseSplitRepository extends JpaRepository<GroupExpenseSplit, UUID> {

    @EntityGraph(attributePaths = {"user", "expense"})
    List<GroupExpenseSplit> findByExpenseGroupId(UUID groupId);

    @EntityGraph(attributePaths = {"user", "expense"})
    List<GroupExpenseSplit> findByExpenseGroupIdIn(Collection<UUID> groupIds);

    @EntityGraph(attributePaths = {"user"})
    List<GroupExpenseSplit> findByExpenseId(UUID expenseId);

    @EntityGraph(attributePaths = {"expense", "expense.group", "user"})
    Optional<GroupExpenseSplit> findByIdAndExpenseGroupId(UUID id, UUID groupId);

    void deleteByExpenseId(UUID expenseId);
}
