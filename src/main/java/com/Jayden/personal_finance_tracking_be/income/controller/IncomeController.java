package com.Jayden.personal_finance_tracking_be.income.controller;

import com.Jayden.personal_finance_tracking_be.income.dto.CreateIncomeRequest;
import com.Jayden.personal_finance_tracking_be.income.dto.IncomeResponse;
import com.Jayden.personal_finance_tracking_be.income.dto.UpdateIncomeRequest;
import com.Jayden.personal_finance_tracking_be.income.service.IncomeService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/v1/incomes")
@RequiredArgsConstructor
public class IncomeController {

    private final IncomeService incomeService;

    @GetMapping
    public ResponseEntity<List<IncomeResponse>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ResponseEntity.ok(incomeService.list(SecurityUtils.currentUserId(), from, to));
    }

    @PostMapping
    public ResponseEntity<IncomeResponse> create(
            @Valid @RequestBody CreateIncomeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(incomeService.create(SecurityUtils.currentUserId(), request));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<IncomeResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateIncomeRequest request
    ) {
        return ResponseEntity.ok(incomeService.update(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        incomeService.delete(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
