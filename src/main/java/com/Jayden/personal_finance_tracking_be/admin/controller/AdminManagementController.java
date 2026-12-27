package com.Jayden.personal_finance_tracking_be.admin.controller;

import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeRateResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeSyncConfigResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminExchangeSyncResultResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminLiveRateQuoteResponse;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminUpdateCategoryRequest;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminUpdatePaymentMethodRequest;
import com.Jayden.personal_finance_tracking_be.admin.dto.AdminUpdateUserRequest;
import com.Jayden.personal_finance_tracking_be.admin.dto.PlatformAnalyticsSnapshotResponse.PlatformUserRecord;
import com.Jayden.personal_finance_tracking_be.admin.service.AdminManagementService;
import com.Jayden.personal_finance_tracking_be.category.dto.CategoryResponse;
import com.Jayden.personal_finance_tracking_be.exchange.service.ExchangeRateSyncService;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminManagementController {

    private final AdminManagementService adminManagementService;
    private final ExchangeRateSyncService exchangeRateSyncService;

    @PatchMapping("/users/{userId}")
    public ResponseEntity<PlatformUserRecord> updateUser(
            @PathVariable UUID userId,
            @Valid @RequestBody AdminUpdateUserRequest request
    ) {
        return ResponseEntity.ok(adminManagementService.updateUser(userId, request));
    }

    @PatchMapping("/categories/{categoryId}")
    public ResponseEntity<CategoryResponse> updateCategory(
            @PathVariable UUID categoryId,
            @Valid @RequestBody AdminUpdateCategoryRequest request
    ) {
        return ResponseEntity.ok(adminManagementService.updateSystemCategory(categoryId, request));
    }

    @DeleteMapping("/categories/{categoryId}")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID categoryId) {
        adminManagementService.deleteOrArchiveSystemCategory(categoryId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/payment-methods/{paymentMethodId}")
    public ResponseEntity<PaymentMethodResponse> updatePaymentMethod(
            @PathVariable UUID paymentMethodId,
            @Valid @RequestBody AdminUpdatePaymentMethodRequest request
    ) {
        return ResponseEntity.ok(adminManagementService.updateSystemPaymentMethod(paymentMethodId, request));
    }

    @DeleteMapping("/payment-methods/{paymentMethodId}")
    public ResponseEntity<Void> deletePaymentMethod(@PathVariable UUID paymentMethodId) {
        adminManagementService.deleteOrArchiveSystemPaymentMethod(paymentMethodId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/exchange-rates")
    public ResponseEntity<List<AdminExchangeRateResponse>> listExchangeRates() {
        return ResponseEntity.ok(adminManagementService.listExchangeRates());
    }

    @PutMapping("/exchange-rates")
    public ResponseEntity<AdminExchangeRateResponse> upsertExchangeRate(
            @Valid @RequestBody AdminExchangeRateResponse.UpsertRequest request
    ) {
        return ResponseEntity.ok(adminManagementService.upsertExchangeRate(request));
    }

    @DeleteMapping("/exchange-rates/{fromCurrency}/{toCurrency}")
    public ResponseEntity<Void> deleteExchangeRate(
            @PathVariable String fromCurrency,
            @PathVariable String toCurrency
    ) {
        adminManagementService.deleteExchangeRate(fromCurrency, toCurrency);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/exchange-rates/sync-config")
    public ResponseEntity<AdminExchangeSyncConfigResponse> getExchangeSyncConfig() {
        return ResponseEntity.ok(exchangeRateSyncService.getSyncConfig());
    }

    @PutMapping("/exchange-rates/sync-config")
    public ResponseEntity<AdminExchangeSyncConfigResponse> updateExchangeSyncConfig(
            @Valid @RequestBody AdminExchangeSyncConfigResponse.UpdateRequest request
    ) {
        return ResponseEntity.ok(exchangeRateSyncService.updateSyncConfig(request));
    }

    @PostMapping("/exchange-rates/sync")
    public ResponseEntity<AdminExchangeSyncResultResponse> triggerExchangeRateSync() {
        return ResponseEntity.ok(exchangeRateSyncService.syncNow());
    }

    @GetMapping("/exchange-rates/live-quote")
    public ResponseEntity<AdminLiveRateQuoteResponse> getLiveExchangeQuote(
            @RequestParam("from") String fromCurrency,
            @RequestParam(name = "to", defaultValue = "MYR") String toCurrency
    ) {
        return ResponseEntity.ok(exchangeRateSyncService.lookupLiveRate(fromCurrency, toCurrency));
    }
}
