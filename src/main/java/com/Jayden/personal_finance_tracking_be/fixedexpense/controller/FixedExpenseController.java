package com.Jayden.personal_finance_tracking_be.fixedexpense.controller;

import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.ApplyFixedExpensesResponse;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.CreateFixedExpenseRequest;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.FixedExpenseResponse;
import com.Jayden.personal_finance_tracking_be.fixedexpense.dto.UpdateFixedExpenseRequest;
import com.Jayden.personal_finance_tracking_be.fixedexpense.service.FixedExpenseService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fixed-expenses")
@RequiredArgsConstructor
public class FixedExpenseController {

    private final FixedExpenseService fixedExpenseService;

    @GetMapping
    public ResponseEntity<List<FixedExpenseResponse>> list() {
        return ResponseEntity.ok(fixedExpenseService.list(SecurityUtils.currentUserId()));
    }

    @PostMapping
    public ResponseEntity<FixedExpenseResponse> create(
            @Valid @RequestBody CreateFixedExpenseRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(fixedExpenseService.create(SecurityUtils.currentUserId(), request));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<FixedExpenseResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateFixedExpenseRequest request
    ) {
        return ResponseEntity.ok(fixedExpenseService.update(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        fixedExpenseService.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/apply")
    public ResponseEntity<ApplyFixedExpensesResponse> applyForMonth(
            @RequestParam(required = false) String yearMonth
    ) {
        return ResponseEntity.ok(fixedExpenseService.applyForMonth(SecurityUtils.currentUserId(), yearMonth));
    }
}
