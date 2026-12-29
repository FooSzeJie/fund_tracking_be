package com.Jayden.personal_finance_tracking_be.bootstrap.controller;

import com.Jayden.personal_finance_tracking_be.bootstrap.dto.BootstrapResponse;
import com.Jayden.personal_finance_tracking_be.bootstrap.service.BootstrapService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bootstrap")
@RequiredArgsConstructor
public class BootstrapController {

    private final BootstrapService bootstrapService;

    @GetMapping
    public ResponseEntity<BootstrapResponse> getBootstrap(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String applyMonth
    ) {
        return ResponseEntity.ok(
                bootstrapService.loadBootstrap(SecurityUtils.currentUserId(), month, applyMonth)
        );
    }
}
