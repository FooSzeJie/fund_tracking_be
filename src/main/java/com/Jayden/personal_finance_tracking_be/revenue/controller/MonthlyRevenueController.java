package com.Jayden.personal_finance_tracking_be.revenue.controller;

import com.Jayden.personal_finance_tracking_be.revenue.dto.MonthlyRevenueResponse;
import com.Jayden.personal_finance_tracking_be.revenue.dto.UpsertMonthlyRevenueRequest;
import com.Jayden.personal_finance_tracking_be.revenue.service.MonthlyRevenueService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/monthly-revenues")
@RequiredArgsConstructor
public class MonthlyRevenueController {

    private final MonthlyRevenueService monthlyRevenueService;

    @GetMapping("/{yearMonth}")
    public ResponseEntity<MonthlyRevenueResponse> getMonthlyRevenue(@PathVariable String yearMonth) {
        return ResponseEntity.ok(monthlyRevenueService.getForMonth(SecurityUtils.currentUserId(), yearMonth));
    }

    @PutMapping("/{yearMonth}")
    public ResponseEntity<MonthlyRevenueResponse> upsertMonthlyRevenue(
            @PathVariable String yearMonth,
            @Valid @RequestBody UpsertMonthlyRevenueRequest request
    ) {
        return ResponseEntity.ok(
                monthlyRevenueService.upsertForMonth(SecurityUtils.currentUserId(), yearMonth, request)
        );
    }

    @DeleteMapping("/{yearMonth}")
    public ResponseEntity<Void> deleteMonthlyRevenue(@PathVariable String yearMonth) {
        monthlyRevenueService.deleteForMonth(SecurityUtils.currentUserId(), yearMonth);
        return ResponseEntity.noContent().build();
    }
}
