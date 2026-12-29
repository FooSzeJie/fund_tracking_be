package com.Jayden.personal_finance_tracking_be.expense.repository;

import com.Jayden.personal_finance_tracking_be.expense.entity.Expense;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, UUID>, JpaSpecificationExecutor<Expense> {

    @Override
    @EntityGraph(attributePaths = {"category", "paymentMethod", "group", "user"})
    Page<Expense> findAll(Specification<Expense> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "paymentMethod", "group", "user"})
    @Query("SELECT e FROM Expense e")
    List<Expense> findAllWithDetails();

    @EntityGraph(attributePaths = {"category", "paymentMethod", "group", "user"})
    Optional<Expense> findWithDetailsById(UUID id);

    boolean existsByCategoryId(UUID categoryId);

    boolean existsByPaymentMethodId(UUID paymentMethodId);

    @Query("""
            SELECT COALESCE(SUM(COALESCE(e.groupAmount, e.amount)), 0)
            FROM Expense e
            WHERE e.group.id = :groupId
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.GROUP
            """)
    BigDecimal sumGroupAmountByGroupId(@Param("groupId") UUID groupId);

    @Query("""
            SELECT e.group.id, COALESCE(SUM(COALESCE(e.groupAmount, e.amount)), 0)
            FROM Expense e
            WHERE e.group.id IN :groupIds
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.GROUP
            GROUP BY e.group.id
            """)
    List<Object[]> sumGroupAmountsByGroupIds(@Param("groupIds") Collection<UUID> groupIds);

    @Query("""
            SELECT MIN(e.expenseDate)
            FROM Expense e
            WHERE e.user.id = :userId
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.DAILY
            """)
    LocalDate findEarliestDailyExpenseDate(@Param("userId") UUID userId);

    @EntityGraph(attributePaths = {"category", "paymentMethod", "user"})
    List<Expense> findAllByGroupIdAndUsageMode(UUID groupId, UsageMode usageMode);

    @EntityGraph(attributePaths = {"category", "paymentMethod", "user"})
    @Query("""
            SELECT e FROM Expense e
            WHERE e.user.id = :userId
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.DAILY
            ORDER BY e.expenseDate DESC, e.createdAt DESC
            """)
    List<Expense> findAllDailyByUserIdWithDetails(@Param("userId") UUID userId);

    @EntityGraph(attributePaths = {"category", "paymentMethod", "group", "user"})
    @Query("""
            SELECT e FROM Expense e
            WHERE e.group.id IN :groupIds
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.GROUP
            ORDER BY e.expenseDate DESC, e.createdAt DESC
            """)
    List<Expense> findAllGroupExpensesByGroupIdsWithDetails(@Param("groupIds") Collection<UUID> groupIds);

    @EntityGraph(attributePaths = {"category", "paymentMethod"})
    @Query("""
            SELECT e FROM Expense e
            WHERE e.user.id = :userId
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.DAILY
              AND e.expenseDate >= :startDate
              AND e.expenseDate <= :endDate
            ORDER BY e.expenseDate DESC, e.createdAt DESC
            """)
    List<Expense> findDailyExpensesForUserBetween(
            @Param("userId") UUID userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @EntityGraph(attributePaths = {"category", "paymentMethod"})
    @Query("""
            SELECT e FROM Expense e
            WHERE e.user.id = :userId
              AND e.usageMode = com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode.DAILY
              AND e.category.id = :categoryId
              AND e.expenseDate >= :startDate
              AND e.expenseDate <= :endDate
            ORDER BY e.expenseDate DESC, e.createdAt DESC
            """)
    List<Expense> findDailyExpensesForUserAndCategoryBetween(
            @Param("userId") UUID userId,
            @Param("categoryId") UUID categoryId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}
