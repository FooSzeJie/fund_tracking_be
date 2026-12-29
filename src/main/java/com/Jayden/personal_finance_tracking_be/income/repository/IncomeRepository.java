package com.Jayden.personal_finance_tracking_be.income.repository;

import com.Jayden.personal_finance_tracking_be.income.entity.Income;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncomeRepository extends JpaRepository<Income, UUID> {

    List<Income> findByUserIdOrderByIncomeDateDescCreatedAtDesc(UUID userId);

    List<Income> findByUserIdAndIncomeDateBetweenOrderByIncomeDateDescCreatedAtDesc(
            UUID userId,
            LocalDate startDate,
            LocalDate endDate
    );

    Optional<Income> findByIdAndUserId(UUID id, UUID userId);
}
