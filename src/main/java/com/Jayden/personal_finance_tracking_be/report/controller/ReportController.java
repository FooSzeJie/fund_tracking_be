package com.Jayden.personal_finance_tracking_be.report.controller;

import com.Jayden.personal_finance_tracking_be.report.dto.MonthlyCategoryDetailResponse;
import com.Jayden.personal_finance_tracking_be.report.dto.MonthlySummaryResponse;
import com.Jayden.personal_finance_tracking_be.report.dto.MonthlyTrendsResponse;
import com.Jayden.personal_finance_tracking_be.report.service.ReportService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/monthly-summary")
    public ResponseEntity<MonthlySummaryResponse> getMonthlySummary(
            @RequestParam(required = false) String month
    ) {
        return ResponseEntity.ok(reportService.getMonthlySummary(SecurityUtils.currentUserId(), month));
    }

    @GetMapping("/monthly-summary/categories/{categoryId}")
    public ResponseEntity<MonthlyCategoryDetailResponse> getMonthlyCategoryDetail(
            @PathVariable UUID categoryId,
            @RequestParam(required = false) String month
    ) {
        return ResponseEntity.ok(
                reportService.getMonthlyCategoryDetail(SecurityUtils.currentUserId(), categoryId, month)
        );
    }

    @GetMapping("/monthly-trends")
    public ResponseEntity<MonthlyTrendsResponse> getMonthlyTrends(
            @RequestParam(defaultValue = "6") int months,
            @RequestParam(required = false) String endMonth
    ) {
        return ResponseEntity.ok(
                reportService.getMonthlyTrends(SecurityUtils.currentUserId(), months, endMonth)
        );
    }
}
