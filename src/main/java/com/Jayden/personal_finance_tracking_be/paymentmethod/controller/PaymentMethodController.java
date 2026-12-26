package com.Jayden.personal_finance_tracking_be.paymentmethod.controller;

import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.CreatePaymentMethodRequest;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.PaymentMethodResponse;
import com.Jayden.personal_finance_tracking_be.paymentmethod.dto.UpdatePaymentMethodRequest;
import com.Jayden.personal_finance_tracking_be.paymentmethod.service.PaymentMethodService;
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
@RequestMapping("/api/v1/payment-methods")
@RequiredArgsConstructor
public class PaymentMethodController {

    private final PaymentMethodService paymentMethodService;

    @GetMapping
    public ResponseEntity<List<PaymentMethodResponse>> listPaymentMethods(
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return ResponseEntity.ok(
                paymentMethodService.listPaymentMethods(SecurityUtils.currentUserId(), includeArchived)
        );
    }

    @PostMapping
    public ResponseEntity<PaymentMethodResponse> createPaymentMethod(
            @Valid @RequestBody CreatePaymentMethodRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentMethodService.createPaymentMethod(SecurityUtils.currentUserId(), request));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<PaymentMethodResponse> updatePaymentMethod(
            @PathVariable UUID id,
            @Valid @RequestBody UpdatePaymentMethodRequest request
    ) {
        return ResponseEntity.ok(
                paymentMethodService.updatePaymentMethod(SecurityUtils.currentUserId(), id, request)
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePaymentMethod(@PathVariable UUID id) {
        paymentMethodService.deletePaymentMethod(SecurityUtils.currentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
