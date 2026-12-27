package com.Jayden.personal_finance_tracking_be.revenue.repository;

import com.Jayden.personal_finance_tracking_be.revenue.entity.MonthlyRevenue;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface MonthlyRevenueRepository extends JpaRepository<MonthlyRevenue, UUID> {

    @EntityGraph(attributePaths = {"user"})
    @Query("SELECT mr FROM MonthlyRevenue mr")
    List<MonthlyRevenue> findAllWithUser();

    Optional<MonthlyRevenue> findByUserIdAndYearMonth(UUID userId, String yearMonth);

    List<MonthlyRevenue> findByUserIdAndYearMonthIn(UUID userId, Collection<String> yearMonths);

    void deleteByUserIdAndYearMonth(UUID userId, String yearMonth);
}
