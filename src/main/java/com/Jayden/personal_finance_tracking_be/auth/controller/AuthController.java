package com.Jayden.personal_finance_tracking_be.auth.controller;

import com.Jayden.personal_finance_tracking_be.auth.dto.AuthResponse;
import com.Jayden.personal_finance_tracking_be.auth.dto.ForgotPasswordRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.ForgotPasswordResponse;
import com.Jayden.personal_finance_tracking_be.auth.dto.LoginRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.LogoutRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RefreshTokenRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.RegisterRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.ResetPasswordRequest;
import com.Jayden.personal_finance_tracking_be.auth.dto.ResetPasswordResponse;
import com.Jayden.personal_finance_tracking_be.auth.service.AuthService;
import com.Jayden.personal_finance_tracking_be.auth.service.PasswordResetService;
import com.Jayden.personal_finance_tracking_be.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request, idempotencyKey));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) LogoutRequest request) {
        authService.logout(SecurityUtils.currentUserId(), request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        return ResponseEntity.ok(passwordResetService.requestPasswordReset(request));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ResetPasswordResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        return ResponseEntity.ok(passwordResetService.resetPassword(request));
    }
}
