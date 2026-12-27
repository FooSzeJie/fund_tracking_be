package com.Jayden.personal_finance_tracking_be.admin.controller;

import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse;
import com.Jayden.personal_finance_tracking_be.admin.service.AdminAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/analytics")
@RequiredArgsConstructor
public class AdminAnalyticsController {

    private final AdminAnalyticsService adminAnalyticsService;

    @GetMapping("/overview")
    public ResponseEntity<PlatformAnalyticsSnapshotResponse> getOverview(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String reportingCurrency
    ) {
        return ResponseEntity.ok(adminAnalyticsService.getOverview(month));
    }
}
