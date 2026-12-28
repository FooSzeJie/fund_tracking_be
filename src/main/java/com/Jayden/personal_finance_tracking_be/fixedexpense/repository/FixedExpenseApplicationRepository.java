package com.Jayden.personal_finance_tracking_be.fixedexpense.repository;

import com.Jayden.personal_finance_tracking_be.fixedexpense.entity.FixedExpenseApplication;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FixedExpenseApplicationRepository extends JpaRepository<FixedExpenseApplication, UUID> {

    boolean existsByFixedExpenseIdAndYearMonth(UUID fixedExpenseId, String yearMonth);

    List<FixedExpenseApplication> findByFixedExpenseIdInAndYearMonth(
            Collection<UUID> fixedExpenseIds,
            String yearMonth
    );

    void deleteByFixedExpenseId(UUID fixedExpenseId);
}
