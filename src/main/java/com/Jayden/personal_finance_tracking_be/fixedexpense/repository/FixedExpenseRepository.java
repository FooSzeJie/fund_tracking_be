package com.Jayden.personal_finance_tracking_be.fixedexpense.repository;

import com.Jayden.personal_finance_tracking_be.fixedexpense.entity.FixedExpense;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FixedExpenseRepository extends JpaRepository<FixedExpense, UUID> {

    @EntityGraph(attributePaths = {"category", "paymentMethod"})
    List<FixedExpense> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @EntityGraph(attributePaths = {"category", "paymentMethod"})
    List<FixedExpense> findByUserIdAndActiveTrueOrderByDayOfMonthAscCreatedAtAsc(UUID userId);

    Optional<FixedExpense> findByIdAndUserId(UUID id, UUID userId);
}
