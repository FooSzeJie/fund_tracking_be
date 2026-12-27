package com.Jayden.personal_finance_tracking_be.expense.controller;

import com.Jayden.personal_finance_tracking_be.common.dto.PagedResponse;
import com.Jayden.personal_finance_tracking_be.expense.dto.CreateExpenseRequest;
import com.Jayden.personal_finance_tracking_be.expense.dto.ExpenseResponse;
import com.Jayden.personal_finance_tracking_be.expense.dto.UpdateExpenseRequest;
import com.Jayden.personal_finance_tracking_be.expense.entity.UsageMode;
import com.Jayden.personal_finance_tracking_be.expense.service.ExpenseService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService expenseService;

    @GetMapping
    public ResponseEntity<PagedResponse<ExpenseResponse>> listExpenses(
            @RequestParam(required = false) UsageMode usageMode,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID paymentMethodId,
            @RequestParam(required = false) UUID groupId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(expenseService.listExpenses(
                SecurityUtils.currentUserId(),
                usageMode,
                month,
                from,
                to,
                categoryId,
                paymentMethodId,
                groupId,
                page,
                size
        ));
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(
            @Valid @RequestBody CreateExpenseRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(expenseService.createExpense(SecurityUtils.currentUserId(), request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExpenseResponse> getExpense(@PathVariable UUID id) {
        return ResponseEntity.ok(expenseService.getExpense(SecurityUtils.currentUserId(), id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ExpenseResponse> updateExpense(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExpenseRequest request
    ) {
        return ResponseEntity.ok(expenseService.updateExpense(SecurityUtils.currentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteExpense(@PathVariable UUID id) {
        expenseService.deleteExpense(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
